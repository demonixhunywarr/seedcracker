package com.azarloo.seedcracker;

import com.azarloo.seedcracker.core.Cracker;
import com.azarloo.seedcracker.core.Session;
import com.azarloo.seedcracker.core.StructureType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.Arrays;
import java.util.List;

/** The main window: what has been collected, what is missing and how long the crack takes. */
public final class CrackerScreen extends Screen {
    private static final int PANEL_WIDTH = 270;
    private static final int PANEL_HEIGHT = 220;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFA0A0A8;
    private static final int GREEN = 0xFF6EE07A;
    private static final int GOLD = 0xFFFFC94D;
    private static final List<StructureType> TYPES = Arrays.stream(StructureType.values())
            .filter(type -> type.addableHere).toList();
    private static int selected; // remembered between openings

    private final Controller controller;
    private int left;
    private int top;
    private boolean confirmClear;
    private Button crackButton;
    private Button autoButton;
    private Button copyButton;
    private Button clearButton;

    CrackerScreen(Controller controller) {
        super(Component.literal("Azarloo Seed Cracker"));
        this.controller = controller;
    }

    @Override
    protected void init() {
        left = (width - PANEL_WIDTH) / 2;
        top = (height - PANEL_HEIGHT) / 2;
        int x = left + 10;

        addRenderableWidget(Button.builder(typeLabel(), button -> {
            selected = (selected + 1) % TYPES.size();
            button.setMessage(typeLabel());
        }).bounds(x, top + 148, 146, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Add (I am in it)"),
                button -> controller.addHere(TYPES.get(selected))).bounds(x + 150, top + 148, 100, 20).build());

        crackButton = addRenderableWidget(Button.builder(Component.literal("Crack seed"), button -> {
            if (controller.isCracking()) controller.stop();
            else controller.crack();
        }).bounds(x, top + 171, 123, 20).build());
        autoButton = addRenderableWidget(Button.builder(Component.literal("Auto-find"),
                button -> controller.toggleAutoFind()).bounds(x + 127, top + 171, 123, 20).build());

        copyButton = addRenderableWidget(Button.builder(Component.literal("Copy seed"), button -> {
            Long seed = controller.session().worldSeed();
            if (seed != null) {
                minecraft.keyboardHandler.setClipboard(Long.toString(seed));
                button.setMessage(Component.literal("Copied!"));
            }
        }).bounds(x, top + 194, 80, 20).build());
        clearButton = addRenderableWidget(Button.builder(Component.literal("Clear data"), button -> {
            if (confirmClear) {
                controller.clear();
                button.setMessage(Component.literal("Clear data"));
            } else {
                button.setMessage(Component.literal("Sure? Click"));
            }
            confirmClear = !confirmClear;
        }).bounds(x + 84, top + 194, 80, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Close"), button -> onClose())
                .bounds(x + 168, top + 194, 82, 20).build());

        updateButtons();
    }

    private Component typeLabel() {
        return Component.literal("< " + Controller.label(TYPES.get(selected)) + " >");
    }

    @Override
    public void tick() {
        updateButtons();
    }

    private void updateButtons() {
        crackButton.setMessage(Component.literal(controller.isCracking() ? "Stop" : "Crack seed"));
        crackButton.active = controller.isCracking() || controller.plan().ready();
        autoButton.setMessage(Component.literal("Auto-find: " + (controller.autoFind() ? "ON" : "OFF")));
        copyButton.active = controller.session().worldSeed() != null;
        clearButton.active = !controller.session().observations().isEmpty();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(left - 1, top - 1, left + PANEL_WIDTH + 1, top + PANEL_HEIGHT + 1, 0xFF8A8A96);
        graphics.fill(left, top, left + PANEL_WIDTH, top + PANEL_HEIGHT, 0xF00C0C10);
        super.render(graphics, mouseX, mouseY, partialTick); // buttons

        graphics.blit(RenderPipelines.GUI_TEXTURED, AzarlooSeedCracker.ICON, left + 10, top + 8, 0, 0, 32, 32, 32, 32);
        graphics.drawString(font, "Azarloo Seed Cracker", left + 50, top + 13, WHITE, true);
        graphics.drawString(font, "Minecraft 1.21.11", left + 50, top + 26, GREY, false);
        graphics.fill(left + 10, top + 45, left + PANEL_WIDTH - 10, top + 46, 0x50FFFFFF);

        Session session = controller.session();
        Cracker.Plan plan = controller.plan();
        int saved = session.observations().size();

        row(graphics, top + 52, "Structures saved", Integer.toString(saved), WHITE);
        if (plan.ready()) {
            row(graphics, top + 64, "Still needed", "0 - ready!", GREEN);
        } else if (plan.moreNeeded() > 0) {
            row(graphics, top + 64, "Still needed", "about " + plan.moreNeeded() + " more", GOLD);
        } else {
            row(graphics, top + 64, "Still needed", "check your entries", 0xFFFF6B6B);
        }
        bar(graphics, top + 75, plan.ready() ? 1 : Math.min(0.95, plan.bits() / plan.bitsNeeded()),
                plan.ready() ? GREEN : GOLD);

        if (controller.isCracking()) {
            double secondsLeft = controller.secondsLeft();
            row(graphics, top + 87, "Time left", secondsLeft < 0 ? "working..." : "at most " + Controller.time(secondsLeft), WHITE);
            bar(graphics, top + 98, controller.progress(), 0xFF5AB4FF);
        } else if (session.worldSeed() != null) {
            row(graphics, top + 87, "Time left", "done", GREEN);
            bar(graphics, top + 98, 1, GREEN);
        } else {
            double estimate = controller.estimateSeconds();
            row(graphics, top + 87, "Crack time",
                    estimate < 0 ? "-" : "up to about " + Controller.time(estimate), WHITE);
            if (plan.ready() && estimate > 30) {
                graphics.drawString(font, "One more structure makes it much faster.", left + 10, top + 98, GREY, false);
            }
        }

        Long seed = session.worldSeed();
        row(graphics, top + 110, "World seed", seed == null ? "not found yet" : Long.toString(seed),
                seed == null ? GREY : GREEN);

        List<FormattedCharSequence> lines = font.split(Component.literal(controller.status()), PANEL_WIDTH - 20);
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            graphics.drawString(font, lines.get(i), left + 10, top + 125 + i * 10, GREY, false);
        }
    }

    private void row(GuiGraphics graphics, int y, String name, String value, int colour) {
        graphics.drawString(font, name, left + 10, y, GREY, false);
        graphics.drawString(font, value, left + PANEL_WIDTH - 10 - font.width(value), y, colour, false);
    }

    private void bar(GuiGraphics graphics, int y, double fraction, int colour) {
        int width = PANEL_WIDTH - 20;
        graphics.fill(left + 10, y, left + 10 + width, y + 5, 0xFF2A2A32);
        graphics.fill(left + 10, y, left + 10 + (int) (width * Math.max(0, Math.min(1, fraction))), y + 5, colour);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
