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
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public final class AimAssist {
    public static boolean aimEnabled = false;
    public static boolean bowEnabled = false;
    public static int preset = 1;
    public static final String[] PRESET_NAMES = {"POUCO", "MEDIO", "MUITO"};
    public static int speedLevel = 3;

    private static KeyMapping keyAim;
    private static KeyMapping keyBow;
    private static KeyMapping keyPreset;
    private static KeyMapping keySpeed;

    private AimAssist() {}

    public static void init() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(AutoArmorProtClient.MOD_ID, "aim"));

        keyAim = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autoarmorprot.aim", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, category));
        keyBow = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autoarmorprot.bow", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, category));
        keyPreset = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autoarmorprot.preset", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, category));
        keySpeed = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autoarmorprot.speed", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) return;

            while (keyAim.consumeClick()) {
                aimEnabled = !aimEnabled;
                client.player.sendOverlayMessage(Component.literal(
                        aimEnabled ? "§aAimAssist: ON" : "§cAimAssist: OFF"));
            }
            while (keyBow.consumeClick()) {
                bowEnabled = !bowEnabled;
                client.player.sendOverlayMessage(Component.literal(
                        bowEnabled ? "§aBowAimbot: ON" : "§cBowAimbot: OFF"));
            }
            while (keyPreset.consumeClick()) {
                preset = (preset + 1) % 3;
                client.player.sendOverlayMessage(Component.literal(
                        "§eForca: " + PRESET_NAMES[preset]));
            }
            while (keySpeed.consumeClick()) {
                speedLevel = (speedLevel % 5) + 1;
                client.player.sendOverlayMessage(Component.literal(
                        "§bVelocidade: " + getSpeedText()));
            }

            if (client.screen != null) return;
            if (client.player.isUsingItem() && client.player.getUseItem().is(Items.BOW) && bowEnabled) {
                tickBowAim(client);
            } else if (aimEnabled) {
                tickAim(client);
            }
        });
    }

    private static void tickAim(Minecraft client) {
        Player player = client.player;
        if (player == null || client.level == null) return;

        double range = getRange();
        AABB box = player.getBoundingBox().inflate(range);
        List<Player> targets = client.level.getEntitiesOfClass(Player.class, box,
                other -> other != player && other.isAlive() && !other.isSpectator()
                        && !other.isInvisible() && player.hasLineOfSight(other));
        if (targets.isEmpty()) return;

        Vec3 eye = player.getEyePosition();
        Player best = null;
        float bestFov = getMaxFov();
        for (Player target : targets) {
            Vec3 point = target.getBoundingBox().getCenter();
            double dx = point.x - eye.x;
            double dy = point.y - eye.y;
            double dz = point.z - eye.z;
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            float targetYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
            float targetPitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
            float yawDifference = Mth.wrapDegrees(targetYaw - player.getYRot());
            float pitchDifference = targetPitch - player.getXRot();
            float fov = (float) Math.sqrt(yawDifference * yawDifference
                    + pitchDifference * pitchDifference);
            if (fov < bestFov) {
                bestFov = fov;
                best = target;
            }
        }
        if (best == null) return;

        Vec3 point = best.getBoundingBox().getCenter();
        double dx = point.x - eye.x;
        double dy = point.y - eye.y;
        double dz = point.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float targetYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
        float targetPitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        float smooth = getBaseSmooth() * getSpeedMultiplier();
        float maxStep = getBaseMaxStep() * getSpeedMultiplier();
        float yawDifference = Mth.wrapDegrees(targetYaw - player.getYRot());
        float pitchDifference = Mth.clamp(targetPitch - player.getXRot(), -8.0f, 8.0f);

        player.setYRot(player.getYRot()
                + Mth.clamp(yawDifference * smooth, -maxStep, maxStep));
        player.setXRot(Mth.clamp(player.getXRot()
                + Mth.clamp(pitchDifference * smooth, -maxStep, maxStep), -90.0f, 90.0f));
    }

    private static void tickBowAim(Minecraft client) {
        Player player = client.player;
        if (player == null || client.level == null) return;

        int useTicks = 72000 - player.getUseItemRemainingTicks();
        float draw = useTicks / 20.0f;
        draw = (draw * draw + draw * 2.0f) / 3.0f;
        draw = Math.min(draw, 1.0f);
        if (draw < 0.5f) return;

        AABB box = player.getBoundingBox().inflate(80.0);
        List<Player> targets = client.level.getEntitiesOfClass(Player.class, box,
                other -> other != player && other.isAlive() && !other.isSpectator()
                        && !other.isInvisible() && player.hasLineOfSight(other));
        Player best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Player target : targets) {
            double distance = player.distanceToSqr(target);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = target;
            }
        }
        if (best == null) return;

        Vec3 eye = player.getEyePosition();
        Vec3 point = best.getBoundingBox().getCenter();
        double dx = point.x - eye.x;
        double dy = point.y - eye.y;
        double dz = point.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 0.5) return;

        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
        float pitch = solveBowPitch(horizontal, dy, draw * 3.0f);
        if (Float.isNaN(pitch)) return;
        player.setYRot(yaw);
        player.setXRot(Mth.clamp(pitch, -90.0f, 90.0f));
    }

    private static float solveBowPitch(double horizontal, double dy, float velocity) {
        double bestError = Double.MAX_VALUE;
        float bestPitch = Float.NaN;
        for (int ticks = 1; ticks <= 200; ticks++) {
            double time = (1.0 - Math.pow(0.99, ticks)) / 0.01;
            double cos = horizontal / (velocity * time);
            if (cos > 1.0 || cos < -1.0) continue;
            double sinAbsolute = Math.sqrt(1.0 - cos * cos);
            for (int sign = 1; sign >= -1; sign -= 2) {
                double sin = sinAbsolute * sign;
                double predictedY = velocity * sin * time - 5.0 * (ticks - time);
                double error = Math.abs(predictedY - dy);
                if (error < bestError) {
                    bestError = error;
                    bestPitch = (float) -Math.toDegrees(Math.atan2(sin, cos));
                }
            }
        }
        return bestPitch;
    }

    public static float getRange() {
        return switch (preset) {
            case 0 -> 5.0f;
            case 2 -> 8.0f;
            default -> 6.5f;
        };
    }

    public static float getMaxFov() {
        return switch (preset) {
            case 0 -> 8.0f;
            case 2 -> 25.0f;
            default -> 15.0f;
        };
    }

    public static float getBaseSmooth() {
        return switch (preset) {
            case 0 -> 0.25f;
            case 2 -> 0.60f;
            default -> 0.40f;
        };
    }

    public static float getBaseMaxStep() {
        return switch (preset) {
            case 0 -> 2.5f;
            case 2 -> 8.0f;
            default -> 4.5f;
        };
    }

    public static float getSpeedMultiplier() {
        return 0.5f + 0.25f * (speedLevel - 1);
    }

    public static String getSpeedText() {
        return String.format("%.2fx", getSpeedMultiplier());
    }
}
