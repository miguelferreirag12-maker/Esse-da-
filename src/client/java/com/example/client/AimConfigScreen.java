package com.example.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class AimConfigScreen extends Screen {

    public AimConfigScreen() {
        super(Component.literal("AutoArmor + AimAssist"));
    }

    @Override
    protected void init() {
        int w = 230, h = 20;
        int x = this.width / 2 - w / 2;
        int y = 40;

        // Auto Armor
        this.addRenderableWidget(Button.builder(
                Component.literal("Auto Armor [H]: " + (AutoArmorProtClient.enabled ? "§aON" : "§cOFF")),
                b -> {
                    AutoArmorProtClient.enabled = !AutoArmorProtClient.enabled;
                    AimAssist.saveConfig();
                    this.rebuildWidgets();
                }
        ).bounds(x, y, w, h).build());
        y += 24;

        // AimAssist
        this.addRenderableWidget(Button.builder(
                Component.literal("AimAssist [J]: " + (AimAssist.enabled ? "§aON" : "§cOFF")),
                b -> {
                    AimAssist.enabled = !AimAssist.enabled;
                    AimAssist.saveConfig();
                    this.rebuildWidgets();
                }
        ).bounds(x, y, w, h).build());
        y += 24;

        // Bow Aimbot
        this.addRenderableWidget(Button.builder(
                Component.literal("Bow Aimbot [B]: " + (AimAssist.bowEnabled ? "§aON" : "§cOFF")),
                b -> {
                    AimAssist.bowEnabled = !AimAssist.bowEnabled;
                    AimAssist.saveConfig();
                    this.rebuildWidgets();
                }
        ).bounds(x, y, w, h).build());
        y += 24;

        // Força
        this.addRenderableWidget(Button.builder(
                Component.literal("Forca: §e" + AimAssist.PRESET_NAMES[AimAssist.preset]),
                b -> {
                    AimAssist.preset = (AimAssist.preset + 1) % 3;
                    AimAssist.saveConfig();
                    this.rebuildWidgets();
                }
        ).bounds(x, y, w, h).build());
        y += 24;

        // Velocidade
        this.addRenderableWidget(Button.builder(
                Component.literal("Velocidade: §b" + AimAssist.getSpeedText()),
                b -> {
                    AimAssist.speedLevel = (AimAssist.speedLevel % 5) + 1;
                    AimAssist.saveConfig();
                    this.rebuildWidgets();
                }
        ).bounds(x, y, w, h).build());
        y += 24;

        // HUD
        this.addRenderableWidget(Button.builder(
                Component.literal("HUD: " + (HudOverlay.visible ? "§aON" : "§cOFF")),
                b -> {
                    HudOverlay.visible = !HudOverlay.visible;
                    AimAssist.saveConfig();
                    this.rebuildWidgets();
                }
        ).bounds(x, y, w, h).build());
        y += 30;

        // Fechar
        this.addRenderableWidget(Button.builder(
                Component.literal("Fechar"),
                b -> this.onClose()
        ).bounds(x, y, w, h).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.text(this.font, this.title, this.width / 2 - this.font.width(this.title) / 2, 18, 0xFFFFFFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        AimAssist.saveConfig();
        super.onClose();
    }
}
