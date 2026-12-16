package com.example.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public final class HudOverlay {
    public static boolean hudVisible = true;

    private HudOverlay() {}

    public static void init() {
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(AutoArmorProtClient.MOD_ID, "hud"),
                HudOverlay::render
        );
    }

    private static void render(GuiGraphicsExtractor graphics, DeltaTracker tick) {
        if (!hudVisible) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui) return;

        int x = 4;
        int y = 4;
        graphics.fill(x, y, x + 175, y + 72, 0x80000000);

        int textY = y + 4;
        graphics.text(minecraft.font,
                "Armor [H]: " + (AutoArmorProtClient.armorEnabled ? "§aON" : "§cOFF"),
                x + 4, textY, 0xFFFFFFFF);
        textY += 12;
        graphics.text(minecraft.font,
                "Aim [J]: " + (AimAssist.aimEnabled ? "§aON" : "§cOFF"),
                x + 4, textY, 0xFFFFFFFF);
        textY += 12;
        graphics.text(minecraft.font,
                "Bow [B]: " + (AimAssist.bowEnabled ? "§aON" : "§cOFF"),
                x + 4, textY, 0xFFFFFFFF);
        textY += 12;
        graphics.text(minecraft.font,
                "Forca [L]: §e" + AimAssist.PRESET_NAMES[AimAssist.preset]
                        + " §7| §b" + AimAssist.getSpeedText(),
                x + 4, textY, 0xFFFFFFFF);
    }
}
