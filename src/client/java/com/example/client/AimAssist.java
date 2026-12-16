package com.example.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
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

@Environment(EnvType.CLIENT)
public class AimAssist {

    public static boolean enabled = false;

    // 0 = Pouco, 1 = Médio, 2 = Muito
    public static int preset = 1;
    public static final String[] PRESET_NAMES = { "POUCO", "MÉDIO", "MUITO" };

    // 1 a 5 -> 0.50x, 0.75x, 1.00x, 1.25x, 1.50x
    public static int speedLevel = 3;

    private static boolean jWasDown = false;
    private static boolean kWasDown = false;

    public static void init() {
        loadConfig();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) return;

            long window = client.getWindow().getWindow();

            // J: liga/desliga AimAssist
            boolean jDown = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_J) == GLFW.GLFW_PRESS;
            if (jDown && !jWasDown) {
                enabled = !enabled;
                client.player.displayClientMessage(
                        Component.literal(enabled ? "§aAimAssist: ON" : "§cAimAssist: OFF"),
                        true
                );
                saveConfig();
            }
            jWasDown = jDown;

            // K: abre tela de configuração
            boolean kDown = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_K) == GLFW.GLFW_PRESS;
            if (kDown && !kWasDown && client.screen == null) {
                client.setScreen(new AimConfigScreen());
            }
            kWasDown = kDown;

            if (!enabled || client.screen != null) return;

            tickAim(client);
        });
    }

    private static void tickAim(Minecraft client) {
        Player player = client.player;
        if (player == null || client.level == null) return;

        double range = getRange();
        AABB box = player.getBoundingBox().inflate(range);

        // Só puxa para outros jogadores (ignora mobs)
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

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("autoarmorprot.properties");
    }

    public static void saveConfig() {
        try {
            Properties p = new Properties();
            p.setProperty("aim_enabled", String.valueOf(enabled));
            p.setProperty("preset", String.valueOf(preset));
            p.setProperty("speed", String.valueOf(speedLevel));
            p.setProperty("hud", String.valueOf(HudOverlay.visible));

            Path path = configPath();
            Files.createDirectories(path.getParent());
            try (BufferedWriter w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                p.store(w, "AutoArmorProt config");
            }
        } catch (Exception ignored) {
        }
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
            preset = Mth.clamp(Integer.parseInt(p.getProperty("preset", "1")), 0, 2);
            speedLevel = Mth.clamp(Integer.parseInt(p.getProperty("speed", "3")), 1, 5);
            HudOverlay.visible = Boolean.parseBoolean(p.getProperty("hud", "true"));
        } catch (Exception ignored) {
        }
    }
}
