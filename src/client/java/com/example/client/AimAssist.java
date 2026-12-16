package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class AimAssist {

    public static boolean enabled = false;
    public static int preset = 1; // 0 = Pouco, 1 = Médio, 2 = Muito
    public static final String[] PRESET_NAMES = { "POUCO", "MEDIO", "MUITO" };
    public static int speedLevel = 3; // 1 a 5

    private static KeyMapping aimKey;
    private static KeyMapping presetKey;
    private static KeyMapping speedKey;

    public static void init() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("autoarmorprot", "aim"));

        aimKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autoarmorprot.aimassist",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
                category
        ));

        presetKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autoarmorprot.preset",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_L,
                category
        ));

        speedKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autoarmorprot.speed",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_O,
                category
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) return;

            while (aimKey.consumeClick()) {
                enabled = !enabled;
                client.player.displayClientMessage(
                        Component.literal(enabled ? "§aAimAssist: ON" : "§cAimAssist: OFF"),
                        true
                );
            }

            while (presetKey.consumeClick()) {
                preset = (preset + 1) % 3;
                client.player.displayClientMessage(
                        Component.literal("§eForca: " + PRESET_NAMES[preset]),
                        true
                );
            }

            while (speedKey.consumeClick()) {
                speedLevel = (speedLevel % 5) + 1;
                client.player.displayClientMessage(
                        Component.literal("§bVelocidade: " + getSpeedText()),
                        true
                );
            }

            if (!enabled || client.screen != null) return;
            tickAim(client);
        });
    }

    private static void tickAim(Minecraft client) {
        Player player = client.player;
        if (player == null || client.level == null) return;

        double range = getRange();
        AABB box = player.getBoundingBox().inflate(range);

        List<Player> targets = client.level.getEntitiesOfClass(
                Player.class,
                box,
                other -> other != player
                        && other.isAlive()
                        && !other.isSpectator()
                        && !other.isInvisible()
                        && player.distanceToSqr(other) <= range * range
                        && player.hasLineOfSight(other)
        );

        if (targets.isEmpty()) return;

        Vec3 eye = player.getEyePosition();
        Player best = null;
        float bestFov = getMaxFov();

        for (Player other : targets) {
            Vec3 tpos = other.getBoundingBox().getCenter();
            double dx = tpos.x - eye.x;
            double dy = tpos.y - eye.y;
            double dz = tpos.z - eye.z;
            double horiz = Math.sqrt(dx * dx + dz * dz);

            float targetYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
            float targetPitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));

            float dYaw = Mth.wrapDegrees(targetYaw - player.getYRot());
            float dPitch = targetPitch - player.getXRot();
            float fov = (float) Math.sqrt(dYaw * dYaw + dPitch * dPitch);

            if (fov < bestFov) {
                bestFov = fov;
                best = other;
            }
        }

        if (best == null) return;

        Vec3 tpos = best.getBoundingBox().getCenter();
        double dx = tpos.x - eye.x;
        double dy = tpos.y - eye.y;
        double dz = tpos.z - eye.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);

        float targetYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
        float targetPitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));

        float mult = getSpeedMultiplier();
        float smooth = getBaseSmooth() * mult;
        float maxStep = getBaseMaxStep() * mult;

        float dYaw = Mth.wrapDegrees(targetYaw - player.getYRot());
        float dPitch = Mth.clamp(targetPitch - player.getXRot(), -4.0f, 4.0f);

        float stepYaw = Mth.clamp(dYaw * smooth, -maxStep, maxStep);
        float stepPitch = Mth.clamp(dPitch * smooth, -maxStep, maxStep);

        player.setYRot(player.getYRot() + stepYaw);
        player.setXRot(Mth.clamp(player.getXRot() + stepPitch, -90.0f, 90.0f));
    }

    public static float getRange() {
        return switch (preset) {
            case 0 -> 4.2f;
            case 2 -> 5.5f;
            default -> 4.8f;
        };
    }

    public static float getMaxFov() {
        return switch (preset) {
            case 0 -> 3.5f;
            case 2 -> 9.0f;
            default -> 6.0f;
        };
    }

    public static float getBaseSmooth() {
        return switch (preset) {
            case 0 -> 0.06f;
            case 2 -> 0.20f;
            default -> 0.12f;
        };
    }

    public static float getBaseMaxStep() {
        return switch (preset) {
            case 0 -> 0.5f;
            case 2 -> 1.6f;
            default -> 1.0f;
        };
    }

    public static float getSpeedMultiplier() {
        return 0.5f + 0.25f * (speedLevel - 1);
    }

    public static String getSpeedText() {
        return String.format("%.2fx", getSpeedMultiplier());
    }
}
