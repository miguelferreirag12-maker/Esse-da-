package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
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

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

public class AimAssist {

    public static boolean enabled = false;
    public static boolean bowEnabled = false;
    public static int preset = 1; // 0 = POUCO, 1 = MEDIO, 2 = MUITO
    public static final String[] PRESET_NAMES = { "POUCO", "MEDIO", "MUITO" };
    public static int speedLevel = 3; // 1..5 -> 0.50x ate 1.50x

    private static KeyMapping aimKey;
    private static KeyMapping bowKey;
    private static KeyMapping presetKey;
    private static KeyMapping speedKey;
    private static KeyMapping configKey;

    public static void init() {
        loadConfig();

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("autoarmorprot", "aim"));

        aimKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autoarmorprot.aimassist", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, category));
        bowKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autoarmorprot.bowaim", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, category));
        presetKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autoarmorprot.preset", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, category));
        speedKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autoarmorprot.speed", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, category));
        configKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autoarmorprot.config", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) return;

            while (aimKey.consumeClick()) {
                enabled = !enabled;
                client.player.sendOverlayMessage(Component.literal(enabled ? "§aAimAssist: ON" : "§cAimAssist: OFF"));
                saveConfig();
            }
            while (bowKey.consumeClick()) {
                bowEnabled = !bowEnabled;
                client.player.sendOverlayMessage(Component.literal(bowEnabled ? "§aBow Aimbot: ON" : "§cBow Aimbot: OFF"));
                saveConfig();
            }
            while (presetKey.consumeClick()) {
                preset = (preset + 1) % 3;
                client.player.sendOverlayMessage(Component.literal("§eForca: " + PRESET_NAMES[preset]));
                saveConfig();
            }
            while (speedKey.consumeClick()) {
                speedLevel = (speedLevel % 5) + 1;
                client.player.sendOverlayMessage(Component.literal("§bVelocidade: " + getSpeedText()));
                saveConfig();
            }
            while (configKey.consumeClick()) {
                if (client.screen == null) {
                    client.setScreen(new AimConfigScreen());
                }
            }

            if (client.screen != null) return;

            boolean usingBow = client.player.isUsingItem() && client.player.getUseItem().is(Items.BOW);
            if (usingBow && bowEnabled) {
                tickBowAim(client);
            } else if (enabled) {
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
                other -> other != player && other.isAlive() && !other.isSpectator() && !other.isInvisible()
                        && player.distanceToSqr(other) <= range * range && player.hasLineOfSight(other));
        if (targets.isEmpty()) return;

        Vec3 eye = player.getEyePosition();
        Player best = null;
        float bestFov = getMaxFov();

        for (Player other : targets) {
            Vec3 tpos = other.getBoundingBox().getCenter();
            double dx = tpos.x - eye.x, dy = tpos.y - eye.y, dz = tpos.z - eye.z;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            float targetYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
            float targetPitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));
            float dYaw = Mth.wrapDegrees(targetYaw - player.getYRot());
            float dPitch = targetPitch - player.getXRot();
            float fov = (float) Math.sqrt(dYaw * dYaw + dPitch * dPitch);
            if (fov < bestFov) { bestFov = fov; best = other; }
        }
        if (best == null) return;

        Vec3 tpos = best.getBoundingBox().getCenter();
        double dx = tpos.x - eye.x, dy = tpos.y - eye.y, dz = tpos.z - eye.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float targetYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
        float targetPitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));

        float mult = getSpeedMultiplier();
        float smooth = getBaseSmooth() * mult;
        float maxStep = getBaseMaxStep() * mult;

        float dYaw = Mth.wrapDegrees(targetYaw - player.getYRot());
        float dPitch = Mth.clamp(targetPitch - player.getXRot(), -8.0f, 8.0f);
        player.setYRot(player.getYRot() + Mth.clamp(dYaw * smooth, -maxStep, maxStep));
        player.setXRot(Mth.clamp(player.getXRot() + Mth.clamp(dPitch * smooth, -maxStep, maxStep), -90.0f, 90.0f));
    }

    private static void tickBowAim(Minecraft client) {
        Player player = client.player;
        if (player == null || client.level == null) return;

        int useTicks = 72000 - player.getUseItemRemainingTicks();
        float f = useTicks / 20.0F;
        f = (f * f + f * 2.0F) / 3.0F;
        if (f > 1.0F) f = 1.0F;
        float v0 = f * 3.0F;
        if (v0 < 0.5F) return;

        double range = 80.0;
        AABB box = player.getBoundingBox().inflate(range);
        List<Player> targets = client.level.getEntitiesOfClass(Player.class, box,
                other -> other != player && other.isAlive() && !other.isSpectator() && !other.isInvisible()
                        && player.distanceToSqr(other) <= range * range && player.hasLineOfSight(other));
        if (targets.isEmpty()) return;

        Player best = null;
        double bestDist = Double.MAX_VALUE;
        for (Player other : targets) {
            double d2 = player.distanceToSqr(other);
            if (d2 < bestDist) { bestDist = d2; best = other; }
        }
        if (best == null) return;

        Vec3 eye = player.getEyePosition();
        Vec3 tpos = best.getBoundingBox().getCenter();
        double dx = tpos.x - eye.x, dy = tpos.y - (eye.y - 0.1), dz = tpos.z - eye.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < 0.5) return;

        float targetYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float targetPitch = solveBowPitch(horiz, dy, v0);
        if (Float.isNaN(targetPitch)) return;

        player.setYRot(targetYaw);
        player.setXRot(Mth.clamp(targetPitch, -90.0F, 90.0F));
    }

    private static float solveBowPitch(double horiz, double dy, float v0) {
        double bestErr = Double.MAX_VALUE;
        float bestPitch = Float.NaN;
        for (int n = 1; n <= 200; n++) {
            double s = (1.0 - Math.pow(0.99, n)) / 0.01;
            double cosTheta = horiz / (v0 * s);
            if (cosTheta > 1.0 || cosTheta < -1.0) continue;
            double sinSq = 1.0 - cosTheta * cosTheta;
            if (sinSq < 0.0) continue;
            double sinAbs = Math.sqrt(sinSq);
            for (int sign = 1; sign >= -1; sign -= 2) {
                double sinTheta = sinAbs * sign;
                double yPred = (v0 * sinTheta) * s - 5.0 * (n - s);
                double err = Math.abs(yPred - dy);
                if (err < bestErr) {
                    bestErr = err;
                    bestPitch = (float) (-Math.toDegrees(Math.atan2(sinTheta, cosTheta)));
                }
            }
        }
        return bestPitch;
    }

    public static float getRange() { return switch (preset) { case 0 -> 5.0f; case 2 -> 8.0f; default -> 6.5f; }; }
    public static float getMaxFov() { return switch (preset) { case 0 -> 8.0f; case 2 -> 25.0f; default -> 15.0f; }; }
    public static float getBaseSmooth() { return switch (preset) { case 0 -> 0.25f; case 2 -> 0.60f; default -> 0.40f; }; }
    public static float getBaseMaxStep() { return switch (preset) { case 0 -> 2.5f; case 2 -> 8.0f; default -> 4.5f; }; }
    public static float getSpeedMultiplier() { return 0.5f + 0.25f * (speedLevel - 1); }
    public static String getSpeedText() { return String.format("%.2fx", getSpeedMultiplier()); }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("autoarmorprot.properties");
    }

    public static void saveConfig() {
        try {
            Properties p = new Properties();
            p.setProperty("aim_enabled", String.valueOf(enabled));
            p.setProperty("bow_enabled", String.valueOf(bowEnabled));
            p.setProperty("preset", String.valueOf(preset));
            p.setProperty("speed", String.valueOf(speedLevel));
            p.setProperty("hud", String.valueOf(HudOverlay.visible));
            p.setProperty("autoarmor", String.valueOf(AutoArmorProtClient.isEnabled()));
            Path path = configPath();
            Files.createDirectories(path.getParent());
            try (BufferedWriter w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                p.store(w, "AutoArmorProt");
            }
        } catch (Exception ignored) {}
    }

    public static void loadConfig() {
        try {
            Path path = configPath();
            if (!Files.exists(path)) return;
            Properties p = new Properties();
            try (BufferedReader r = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                p.load(r);
            }
            enabled = Boolean.parseBoolean(p.getProperty("aim_enabled", "false"));
            bowEnabled = Boolean.parseBoolean(p.getProperty("bow_enabled", "false"));
            preset = Mth.clamp(Integer.parseInt(p.getProperty("preset", "1")), 0, 2);
            speedLevel = Mth.clamp(Integer.parseInt(p.getProperty("speed", "3")), 1, 5);
            HudOverlay.visible = Boolean.parseBoolean(p.getProperty("hud", "true"));
            AutoArmorProtClient.setEnabled(Boolean.parseBoolean(p.getProperty("autoarmor", "true")));
        } catch (Exception ignored) {}
    }
}
