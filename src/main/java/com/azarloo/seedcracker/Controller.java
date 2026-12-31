package com.azarloo.seedcracker;

import com.azarloo.seedcracker.core.Cracker;
import com.azarloo.seedcracker.core.Observation;
import com.azarloo.seedcracker.core.Session;
import com.azarloo.seedcracker.core.StructureType;
import com.azarloo.seedcracker.core.WorldSeeds;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Everything the commands, the GUI and the HUD share. Only used from the game thread. */
public final class Controller {
    private final Path dataDirectory;
    private final int threads = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
    private final AutoFinder autoFinder = new AutoFinder();

    private Session session = Session.temporary();
    private Cracker.Plan plan = Cracker.plan(List.of(), true);
    private volatile Cracker.Speed speed;
    private boolean measuring;

    private Cracker running;
    private long startedAt;
    private long foundAt;
    private String status = "Find structures, then press Crack.";
    private boolean openRequested;
    private boolean autoFind = true;

    Controller(Path dataDirectory) {
        this.dataDirectory = dataDirectory;
    }

    // ---- world events ----

    public void onWorldJoined(long hashedSeed) {
        measureSpeed();
        if (session.hashedSeed() != null && session.hashedSeed() == hashedSeed) return; // same world, new dimension
        stopQuietly();
        try {
            session = Session.load(dataDirectory, hashedSeed);
        } catch (IOException e) {
            AzarlooSeedCracker.LOGGER.error("Could not load saved structures", e);
            session = Session.temporary();
        }
        autoFinder.reset();
        refreshPlan();
        if (session.worldSeed() != null) {
            say(Component.literal("Seed of this world: ").append(copyable(Long.toString(session.worldSeed()))));
        }
    }

    void onDisconnect() {
        stopQuietly();
        session = Session.temporary();
        autoFinder.reset();
        refreshPlan();
    }

    void tick(Minecraft client) {
        if (autoFind) autoFinder.tick(client, this);
    }

    private void measureSpeed() {
        if (speed != null || measuring) return;
        measuring = true;
        Thread thread = new Thread(() -> speed = Cracker.measureSpeed(), "azarloo-benchmark");
        thread.setDaemon(true);
        thread.start();
    }

    // ---- data ----

    /** Adds the structure the player is standing in the middle of. */
    void addHere(StructureType type) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null || client.level == null) return;
        if (client.level.dimension() != Level.OVERWORLD) {
            say("Only overworld structures can be added.");
            return;
        }
        BlockPos pos = player.blockPosition();
        // A monument is centred on a chunk corner, the other structures sit inside their first chunk.
        int shift = type == StructureType.OCEAN_MONUMENT ? 8 : 0;
        add(new Observation(type, Math.floorDiv(pos.getX() + shift, 16), Math.floorDiv(pos.getZ() + shift, 16)), false);
    }

    void add(Observation observation, boolean automatic) {
        String name = label(observation.type());
        switch (session.add(observation)) {
            case ADDED -> {
                save(session);
                refreshPlan();
                String next = plan.ready() ? "Ready to crack!" : plan.problem();
                say((automatic ? "Auto-found " : "Saved ") + name + " at chunk " + observation.chunkX() + ", "
                        + observation.chunkZ() + ". " + next);
            }
            case DUPLICATE -> {
                if (!automatic) say("That " + name + " is already saved.");
            }
            case IMPOSSIBLE -> {
                if (!automatic) say("A " + name + " cannot start in this chunk. Stand in its middle and try again.");
            }
            case REGION_TAKEN -> {
                if (!automatic) say("A different " + name + " is already saved for this area, so one is wrong. See /azarloo list.");
            }
        }
    }

    void remove(int number) {
        if (session.remove(number - 1)) {
            save(session);
            refreshPlan();
            say("Removed entry " + number + ".");
        } else {
            say("There is no entry " + number + ".");
        }
    }

    void clear() {
        stopQuietly();
        session.clear();
        save(session);
        autoFinder.reset();
        refreshPlan();
        say("Cleared all structures for this world.");
    }

    private void save(Session target) {
        try {
            target.save();
        } catch (IOException e) {
            AzarlooSeedCracker.LOGGER.error("Could not save structures", e);
        }
    }

    private void refreshPlan() {
        plan = Cracker.plan(session.observations(), session.hashedSeed() != null);
    }

    // ---- cracking ----

    void crack() {
        if (running != null) {
            say("Already cracking.");
            return;
        }
        refreshPlan();
        if (!plan.ready()) {
            say(plan.problem());
            return;
        }
        Cracker cracker = new Cracker();
        List<Observation> data = session.observations();
        Long hashedSeed = session.hashedSeed();
        Session owner = session;
        running = cracker;
        startedAt = System.nanoTime();

        double estimate = estimateSeconds();
        say("Cracking started" + (estimate < 0 ? "." : ". Takes up to about " + time(estimate) + "."));

        Thread thread = new Thread(() -> {
            try {
                Cracker.Result result = cracker.crack(data, hashedSeed, threads);
                Minecraft.getInstance().execute(() -> finished(cracker, owner, result));
            } catch (Throwable error) {
                AzarlooSeedCracker.LOGGER.error("Cracking failed", error);
                Minecraft.getInstance().execute(() -> {
                    if (running != cracker) return;
                    running = null;
                    say("Cracking failed: " + error.getClass().getSimpleName() + ". See the game log.");
                });
            }
        }, "azarloo-crack");
        thread.setDaemon(true);
        thread.start();
    }

    private void finished(Cracker cracker, Session owner, Cracker.Result result) {
        if (running != cracker) return; // stopped, or the world changed
        running = null;
        switch (result.status()) {
            case FOUND -> {
                owner.setWorldSeed(result.worldSeed());
                save(owner);
                foundAt = System.nanoTime();
                say(Component.literal("World seed: ").append(copyable(Long.toString(result.worldSeed()))));
            }
            case PARTIAL -> {
                say(result.message());
                for (long seed : result.structureSeeds().stream().limit(3).toList()) {
                    say(Component.literal("Structure seed: ").append(copyable(Long.toString(seed))));
                    for (long possible : WorldSeeds.randomSeedsFor(seed).stream().limit(3).toList()) {
                        say(Component.literal("  Possible world seed: ").append(copyable(Long.toString(possible))));
                    }
                }
            }
            default -> say(result.message());
        }
    }

    void stop() {
        if (running == null) {
            say("Nothing is running.");
            return;
        }
        stopQuietly();
        say("Stopped.");
    }

    private void stopQuietly() {
        if (running != null) running.cancel();
        running = null;
        foundAt = 0;
    }

    // ---- what the GUI and HUD show ----

    Session session() {
        return session;
    }

    Cracker.Plan plan() {
        return plan;
    }

    String status() {
        return status;
    }

    boolean isCracking() {
        return running != null;
    }

    double progress() {
        return running == null ? 0 : running.progress();
    }

    boolean justFound() {
        return foundAt != 0 && System.nanoTime() - foundAt < 20_000_000_000L;
    }

    /** Worst-case crack time for the current data, or -1 if it cannot be estimated yet. */
    double estimateSeconds() {
        Cracker.Speed measured = speed;
        return plan.ready() && measured != null ? plan.seconds(measured, threads) : -1;
    }

    /** Longest time the running crack should still need, or -1 if unknown. It can finish sooner. */
    double secondsLeft() {
        if (running == null) return -1;
        double elapsed = (System.nanoTime() - startedAt) / 1e9;
        double done = running.progress();
        if (done > 0.005 && elapsed > 1.5) return elapsed * (1 - done) / done;
        double estimate = estimateSeconds();
        return estimate < 0 ? -1 : Math.max(1, estimate - elapsed);
    }

    boolean autoFind() {
        return autoFind;
    }

    void toggleAutoFind() {
        autoFind = !autoFind;
        say("Auto-find is " + (autoFind ? "on." : "off."));
    }

    void requestOpen() {
        openRequested = true;
    }

    boolean consumeOpenRequest() {
        boolean requested = openRequested;
        openRequested = false;
        return requested;
    }

    // ---- text ----

    void say(String text) {
        say(Component.literal(text));
    }

    private void say(Component text) {
        status = text.getString();
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(Component.literal("[Azarloo] ").withStyle(ChatFormatting.GOLD)
                    .append(Component.empty().withStyle(ChatFormatting.WHITE).append(text)), false);
        }
    }

    private static MutableComponent copyable(String value) {
        return Component.literal(value).withStyle(style -> style
                .withColor(ChatFormatting.GREEN)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent.CopyToClipboard(value))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to copy"))));
    }

    static String label(StructureType type) {
        String words = type.id.replace('_', ' ');
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    static String time(double seconds) {
        if (seconds < 1) return "1 s";
        long total = (long) Math.ceil(seconds);
        if (total < 60) return total + " s";
        if (total < 3600) return total / 60 + " min " + total % 60 + " s";
        return total / 3600 + " h " + total % 3600 / 60 + " min";
    }
}
