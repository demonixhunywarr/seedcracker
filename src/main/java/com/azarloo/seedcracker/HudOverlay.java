package com.azarloo.seedcracker;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;

/** Small corner box with the time left, so you can keep playing while it cracks. */
final class HudOverlay {
    private HudOverlay() {
    }

    static void render(GuiGraphics graphics, DeltaTracker tracker) {
        Minecraft client = Minecraft.getInstance();
        Controller controller = AzarlooSeedCracker.controller();
        if (client.screen instanceof CrackerScreen) return;

        String text;
        if (controller.isCracking()) {
            double left = controller.secondsLeft();
            text = "Cracking " + (int) (controller.progress() * 100) + "%"
                    + (left < 0 ? "" : " - at most " + Controller.time(left));
        } else if (controller.justFound()) {
            text = "Seed found! Press " + AzarlooSeedCracker.openKey().getTranslatedKeyMessage().getString();
        } else {
            return;
        }

        int width = client.font.width(text) + 30;
        graphics.fill(4, 4, 4 + width, 28, 0xC00C0C10);
        graphics.blit(RenderPipelines.GUI_TEXTURED, AzarlooSeedCracker.ICON, 8, 8, 0, 0, 16, 16, 16, 16);
        graphics.drawString(client.font, text, 28, 12, 0xFFFFFFFF, true);
        if (controller.isCracking()) {
            graphics.fill(4, 26, 4 + (int) (width * controller.progress()), 28, 0xFF5AB4FF);
        }
    }
}
