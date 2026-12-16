package com.example.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

public class HudOverlay {

    public static boolean visible = true;

    public static void init() {
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("autoarmorprot", "hud"),
                HudOverlay::extract
        );
    }

    private static void extract(GuiGraphicsExtractor graphics, DeltaTracker tickCounter) {
        if (!visible) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        int x = 4, y = 4, w = 185, h = 76;
        graphics.fill(x, y, x + w, y + h, 0x80000000);

        int ty = y + 4;
        graphics.text(mc.font, "AutoArmor [H]: " + (AutoArmorProtClient.isEnabled() ? "§aON" : "§cOFF"), x + 4, ty, 0xFFFFFFFF);
        ty += 12;
        graphics.text(mc.font, "AimAssist [J]: " + (AimAssist.enabled ? "§aON" : "§cOFF"), x + 4, ty, 0xFFFFFFFF);
        ty += 12;
        graphics.text(mc.font, "BowAim [B]: " + (AimAssist.bowEnabled ? "§aON" : "§cOFF"), x + 4, ty, 0xFFFFFFFF);
        ty += 12;
        graphics.text(mc.font, "Forca [L]: §e" + AimAssist.PRESET_NAMES[AimAssist.preset] + " §7| §b" + AimAssist.getSpeedText(), x + 4, ty, 0xFFFFFFFF);
        ty += 12;
        graphics.text(mc.font, "§7[K] Menu de Config", x + 4, ty, 0xFFFFFFFF);
    }
}
