package com.azarloo.seedcracker;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AzarlooSeedCracker implements ClientModInitializer {
    public static final String MOD_ID = "azarloo-seed-cracker";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final Identifier ICON = Identifier.fromNamespaceAndPath(MOD_ID, "icon.png");

    private static Controller controller;
    private static KeyMapping openKey;

    public static Controller controller() {
        return controller;
    }

    public static KeyMapping openKey() {
        return openKey;
    }

    @Override
    public void onInitializeClient() {
        controller = new Controller(FabricLoader.getInstance().getConfigDir().resolve(MOD_ID));

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
        openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.azarloo-seed-cracker.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(Commands.build(controller)));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean open = controller.consumeOpenRequest();
            while (openKey.consumeClick()) open = true;
            if (open && client.player != null) client.setScreen(new CrackerScreen(controller));
            controller.tick(client);
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> controller.onDisconnect());

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "status"), HudOverlay::render);
    }
}
