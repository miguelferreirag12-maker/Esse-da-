package com.example.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class AimConfigScreen extends Screen {

    public AimConfigScreen() {
        super(Component.literal("Auto Armor + AimAssist"));
    }

    @Override
    protected void init() {
        int w = 230, h = 20;
        int x = this.width / 2 - w / 2;
        int y = 45;

        this.addRenderableWidget(Button.builder(
                Component.literal("AimAssist: " + (AimAssist.enabled ? "§aON" : "§cOFF")),
                b -> {
                    AimAssist.enabled = !AimAssist.enabled;
                    AimAssist.saveConfig();
                    this.rebuildWidgets();
                }
        ).bounds(x, y, w, h).build());
        y += 26;

        this.addRenderableWidget(Button.builder(
                Component.literal("Força: §e" + AimAssist.PRESET_NAMES[AimAssist.preset] + " §7(clique)"),
                b -> {
                    AimAssist.preset = (AimAssist.preset + 1) % 3;
                    AimAssist.saveConfig();
                    this.rebuildWidgets();
                }
        ).bounds(x, y, w, h).build());
        y += 26;

        this.addRenderableWidget(Button.builder(
                Component.literal("Velocidade: §b" + AimAssist.getSpeedText() + " §7(clique)"),
                b -> {
                    AimAssist.speedLevel = (AimAssist.speedLevel % 5) + 1;
                    AimAssist.saveConfig();
                    this.rebuildWidgets();
                }
        ).bounds(x, y, w, h).build());
        y += 26;

        this.addRenderableWidget(Button.builder(
                Component.literal("Auto Armor: " + (AutoArmorProtClient.enabled ? "§aON" : "§cOFF")),
                b -> {
                    AutoArmorProtClient.enabled = !AutoArmorProtClient.enabled;
                    AimAssist.saveConfig();
                    if (this.minecraft != null && this.minecraft.player != null) {
                        this.minecraft.player.displayClientMessage(
                                Component.literal(AutoArmorProtClient.enabled ? "§aAutoArmor: ON" : "§cAutoArmor: OFF"),
                                true
                        );
                    }
                    this.rebuildWidgets();
                }
        ).bounds(x, y, w, h).build());
        y += 26;

        this.addRenderableWidget(Button.builder(
                Component.literal("HUD: " + (HudOverlay.visible ? "§aON" : "§cOFF")),
                b -> {
                    HudOverlay.visible = !HudOverlay.visible;
                    AimAssist.saveConfig();
                    this.rebuildWidgets();
                }
        ).bounds(x, y, w, h).build());
        y += 32;

        this.addRenderableWidget(Button.builder(
                Component.literal("Fechar"),
                b -> this.onClose()
        ).bounds(x, y, w, h).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.text(this.font, this.title, this.width / 2 - this.font.width(this.title) / 2, 18, 0xFFFFFFFF, true);
        String hint = "§7Pouco = quase não puxa | Muito = puxa mais";
        graphics.text(this.font, hint, this.width / 2 - this.font.width(hint) / 2, this.height - 28, 0xFFAAAAAA, true);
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
