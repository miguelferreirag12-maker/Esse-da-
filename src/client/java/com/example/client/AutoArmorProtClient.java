package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemEnchantments;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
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

public class AutoArmorProtClient implements ClientModInitializer {

    public static final String MOD_ID = "autoarmorprot";

    // ---------- Auto Armor ----------
    public static boolean armorEnabled = true;
    private static final int[] ARMOR_SLOTS = { 5, 6, 7, 8 };
    private static final int INV_START = 9, INV_END = 44;
    private static final int SWAP_COOLDOWN = 3, MAX_SWAPS = 8;
    private static int swapCooldown = 0, swapsThisOpening = 0;
    private static boolean inventoryWasOpen = false;

    // ---------- AimAssist (PvP) ----------
    public static boolean aimEnabled = false;
    public static int aimPreset = 1; // 0=POUCO, 1=MEDIO, 2=MUITO
    public static final String[] PRESET_NAMES = { "POUCO", "MEDIO", "MUITO" };
    public static int aimSpeed = 3; // 1..5

    // ---------- Bow Aimbot ----------
    public static boolean bowEnabled = false;
    public static boolean bowAutoShoot = false;
    public static int bowPreset = 1;
    public static int bowSpeed = 3; // 1..5

    // ---------- HUD ----------
    public static boolean hudVisible = true;

    private static KeyMapping keyArmor, keyAim, keyBow, keyAutoShoot;
    private static KeyMapping keyAimPreset, keyAimSpeed, keyBowPreset, keyBowSpeed;
    private static KeyMapping keyMenu;

    @Override
    public void onInitializeClient() {
        loadConfig();

        KeyMapping.Category cat = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main"));

        keyArmor = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".armor", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, cat));
        keyAim = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".aim", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, cat));
        keyBow = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".bow", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, cat));
        keyAutoShoot = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".autoshoot", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, cat));
        keyAimPreset = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".aimpreset", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, cat));
        keyAimSpeed = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".aimspeed", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, cat));
        keyBowPreset = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".bowpreset", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, cat));
        keyBowSpeed = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".bowspeed", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, cat));
        keyMenu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, cat));

        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(MOD_ID, "hud"),
                AutoArmorProtClient::renderHud
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) return;

            while (keyArmor.consumeClick()) {
                armorEnabled = !armorEnabled;
                client.player.sendOverlayMessage(Component.literal(armorEnabled ? "§aAutoArmor: ON" : "§cAutoArmor: OFF"));
                saveConfig();
            }
            while (keyAim.consumeClick()) {
                aimEnabled = !aimEnabled;
                client.player.sendOverlayMessage(Component.literal(aimEnabled ? "§aAimAssist: ON" : "§cAimAssist: OFF"));
                saveConfig();
            }
            while (keyBow.consumeClick()) {
                bowEnabled = !bowEnabled;
                client.player.sendOverlayMessage(Component.literal(bowEnabled ? "§aBowAimbot: ON" : "§cBowAimbot: OFF"));
                saveConfig();
            }
            while (keyAutoShoot.consumeClick()) {
                bowAutoShoot = !bowAutoShoot;
                client.player.sendOverlayMessage(Component.literal(bowAutoShoot ? "§aBow Auto-Shoot: ON" : "§cBow Auto-Shoot: OFF"));
                saveConfig();
            }
            while (keyAimPreset.consumeClick()) {
                aimPreset = (aimPreset + 1) % 3;
                client.player.sendOverlayMessage(Component.literal("§eForca Aim: " + PRESET_NAMES[aimPreset]));
                saveConfig();
            }
            while (keyAimSpeed.consumeClick()) {
                aimSpeed = (aimSpeed % 5) + 1;
                client.player.sendOverlayMessage(Component.literal("§bVeloc Aim: " + getAimSpeedText()));
                saveConfig();
            }
            while (keyBowPreset.consumeClick()) {
                bowPreset = (bowPreset + 1) % 3;
                client.player.sendOverlayMessage(Component.literal("§eForca Bow: " + PRESET_NAMES[bowPreset]));
                saveConfig();
            }
            while (keyBowSpeed.consumeClick()) {
                bowSpeed = (bowSpeed % 5) + 1;
                client.player.sendOverlayMessage(Component.literal("§bVeloc Bow: " + getBowSpeedText()));
                saveConfig();
            }
            while (keyMenu.consumeClick()) {
                if (client.screen == null) client.setScreen(new ConfigScreen());
            }

            // Aim / Bow só com a tela fechada
            if (client.screen == null) {
                boolean usingBow = client.player.isUsingItem() && client.player.getUseItem().is(Items.BOW);
                if (usingBow && bowEnabled) {
                    tickBowAim(client);
                } else if (aimEnabled) {
                    tickAim(client);
                }
            }

            // Auto Armor (roda mesmo com o inventário aberto)
            if (swapCooldown > 0) {
                swapCooldown--;
            } else if (armorEnabled) {
                boolean invOpen = client.screen instanceof InventoryScreen;
                if (!invOpen) {
                    inventoryWasOpen = false;
                    swapsThisOpening = 0;
                } else {
                    GameType mode = client.gameMode != null ? client.gameMode.getPlayerMode() : null;
                    if (mode == GameType.SURVIVAL || mode == GameType.ADVENTURE) {
                        if (!inventoryWasOpen) {
                            inventoryWasOpen = true;
                            swapsThisOpening = 0;
                        }
                        if (swapsThisOpening < MAX_SWAPS) {
                            tickAutoArmor(client);
                        }
                    }
                }
            }
        });
    }

    // ================= AUTO ARMOR =================

    private static void tickAutoArmor(Minecraft client) {
        Player player = client.player;
        if (player == null || client.gameMode == null) return;

        var menu = player.inventoryMenu;
        if (menu == null) return;

        for (int armorSlotId : ARMOR_SLOTS) {
            ItemStack equipped = menu.getSlot(armorSlotId).getItem();
            if (armorSlotId == 6 && equipped.is(Items.ELYTRA)) continue;

            EquipmentSlot equipSlot = switch (armorSlotId) {
                case 5 -> EquipmentSlot.HEAD;
                case 6 -> EquipmentSlot.CHEST;
                case 7 -> EquipmentSlot.LEGS;
                case 8 -> EquipmentSlot.FEET;
                default -> null;
            };
            if (equipSlot == null) continue;

            double equippedScore = equipped.isEmpty() ? -1.0 : computeScore(equipped, client);
            int bestSlot = -1;
            double bestScore = equippedScore;

            for (int slotId = INV_START; slotId <= INV_END; slotId++) {
                ItemStack candidate = menu.getSlot(slotId).getItem();
                if (candidate.isEmpty()) continue;
                var eq = candidate.get(DataComponents.EQUIPPABLE);
                if (eq == null || eq.slot() != equipSlot) continue;

                double s = computeScore(candidate, client);
                if (s > bestScore) {
                    bestScore = s;
                    bestSlot = slotId;
                }
            }

            if (bestSlot == -1) continue;

            int containerId = menu.containerId;
            if (equipped.isEmpty()) {
                clickSlot(client, containerId, bestSlot, 0, ContainerInput.QUICK_MOVE);
            } else {
                clickSlot(client, containerId, bestSlot, 0, ContainerInput.PICKUP);
                clickSlot(client, containerId, armorSlotId, 0, ContainerInput.PICKUP);
                clickSlot(client, containerId, bestSlot, 0, ContainerInput.PICKUP);
            }

            swapCooldown = SWAP_COOLDOWN;
            swapsThisOpening++;
            return;
        }
    }

    private static void clickSlot(Minecraft client, int containerId, int slot, int button, ContainerInput input) {
        if (client.gameMode == null || client.player == null) return;
        client.gameMode.clickSlot(containerId, slot, button, input, client.player);
    }

    private static double computeScore(ItemStack stack, Minecraft client) {
        double armor = 0.0, toughness = 0.0;

        ItemAttributeModifiers attr = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (attr != null) {
            for (ItemAttributeModifiers.Entry entry : attr.modifiers()) {
                double amount = entry.modifier().amount();
                if (entry.attribute().is(Attributes.ARMOR)) armor += amount;
                else if (entry.attribute().is(Attributes.ARMOR_TOUGHNESS)) toughness += amount;
            }
        }

        int protection = 0;
        if (client.level != null) {
            var holderOpt = client.level.registryAccess().get(Enchantments.PROTECTION);
            if (holderOpt.isPresent()) {
                ItemEnchantments ench = stack.get(DataComponents.ENCHANTMENTS);
                if (ench != null) protection = ench.getLevel(holderOpt.get());
            }
        }

        return armor + (toughness * 0.5) + (protection * 1.0);
    }

    // ================= AIM ASSIST =================

    private static void tickAim(Minecraft client) {
        Player player = client.player;
        if (player == null || client.level == null) return;

        double range = getAimRange();
        AABB box = player.getBoundingBox().inflate(range);

        List<Player> targets = client.level.getEntitiesOfClass(Player.class, box,
                o -> o != player && o.isAlive() && !o.isSpectator() && !o.isInvisible()
                        && player.distanceToSqr(o) <= range * range && player.hasLineOfSight(o));
        if (targets.isEmpty()) return;

        Vec3 eye = player.getEyePosition();
        Player best = null;
        float bestFov = getAimMaxFov();

        for (Player o : targets) {
            Vec3 t = o.getBoundingBox().getCenter();
            double dx = t.x - eye.x, dy = t.y - eye.y, dz = t.z - eye.z;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            float tyaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
            float tpitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));
            float dyaw = Mth.wrapDegrees(tyaw - player.getYRot());
            float dpitch = tpitch - player.getXRot();
            float fov = (float) Math.sqrt(dyaw * dyaw + dpitch * dpitch);
            if (fov < bestFov) { bestFov = fov; best = o; }
        }
        if (best == null) return;

        Vec3 t = best.getBoundingBox().getCenter();
        double dx = t.x - eye.x, dy = t.y - eye.y, dz = t.z - eye.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float tyaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
        float tpitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));

        float mult = getAimSpeedMultiplier();
        float smooth = getAimBaseSmooth() * mult;
        float maxStep = getAimBaseMaxStep() * mult;

        float dyaw = Mth.wrapDegrees(tyaw - player.getYRot());
        float dpitch = Mth.clamp(tpitch - player.getXRot(), -8.0f, 8.0f);

        player.setYRot(player.getYRot() + Mth.clamp(dyaw * smooth, -maxStep, maxStep));
        player.setXRot(Mth.clamp(player.getXRot() + Mth.clamp(dpitch * smooth, -maxStep, maxStep), -90f, 90f));
    }

    // ================= BOW AIMBOT =================

    private static void tickBowAim(Minecraft client) {
        Player player = client.player;
        if (player == null || client.level == null) return;

        int useTicks = 72000 - player.getUseItemRemainingTicks();
        float f = useTicks / 20.0f;
        f = (f * f + f * 2.0f) / 3.0f;
        if (f > 1.0f) f = 1.0f;
        float v0 = f * 3.0f;
        if (v0 < 0.5f) return;

        double range = getBowRange();
        AABB box = player.getBoundingBox().inflate(range);

        List<Player> targets = client.level.getEntitiesOfClass(Player.class, box,
                o -> o != player && o.isAlive() && !o.isSpectator() && !o.isInvisible()
                        && player.distanceToSqr(o) <= range * range && player.hasLineOfSight(o));
        if (targets.isEmpty()) return;

        Vec3 eye = player.getEyePosition();
        Player best = null;
        float bestFov = getBowMaxFov();

        for (Player o : targets) {
            Vec3 t = o.getBoundingBox().getCenter();
            double dx = t.x - eye.x, dy = t.y - eye.y, dz = t.z - eye.z;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            float tyaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
            float tpitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));
            float dyaw = Mth.wrapDegrees(tyaw - player.getYRot());
            float dpitch = tpitch - player.getXRot();
            float fov = (float) Math.sqrt(dyaw * dyaw + dpitch * dpitch);
            if (fov < bestFov) { bestFov = fov; best = o; }
        }
        if (best == null) return;

        // Lead (previsão de movimento) em 2 iterações
        Vec3 vel = best.getDeltaMovement();
        Vec3 base = best.getBoundingBox().getCenter();
        double px = base.x, py = base.y, pz = base.z;

        float finalYaw = player.getYRot();
        float finalPitch = player.getXRot();
        double flightTicks = 0;
        boolean solved = false;

        for (int iter = 0; iter < 2; iter++) {
            double dx = px - eye.x;
            double dy = py - (eye.y - 0.1);
            double dz = pz - eye.z;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            if (horiz < 0.5) return;

            Sol sol = solveBow(horiz, dy, v0);
            if (!sol.valid) return;

            finalYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
            finalPitch = sol.pitch;
            flightTicks = sol.ticks;
            solved = true;

            px = base.x + vel.x * flightTicks * 0.85;
            py = base.y + vel.y * flightTicks * 0.85;
            pz = base.z + vel.z * flightTicks * 0.85;
        }

        if (!solved) return;

        float mult = getBowSpeedMultiplier();
        float smooth = getBowBaseSmooth() * mult;
        float maxStep = getBowBaseMaxStep() * mult;

        float dyaw = Mth.wrapDegrees(finalYaw - player.getYRot());
        float dpitch = Mth.clamp(finalPitch - player.getXRot(), -maxStep, maxStep);

        player.setYRot(player.getYRot() + Mth.clamp(dyaw * smooth, -maxStep, maxStep));
        player.setXRot(Mth.clamp(player.getXRot() + Mth.clamp(dpitch * smooth, -maxStep, maxStep), -90f, 90f));

        // Auto-Shoot na força máxima (20 ticks) e alvo já na mira
        if (bowAutoShoot && useTicks >= 20) {
            float errYaw = Math.abs(Mth.wrapDegrees(finalYaw - player.getYRot()));
            float errPitch = Math.abs(finalPitch - player.getXRot());
            if (errYaw <= 4.0f && errPitch <= 4.0f) {
                client.gameMode.releaseUsingItem(player);
            }
        }
    }

    private record Sol(boolean valid, float pitch, double ticks) {}

    private static Sol solveBow(double horiz, double dy, float v0) {
        double val = 1.0 - (horiz * 0.01) / v0;
        if (val <= 0.0001) return new Sol(false, 0, 0);

        double tMin = Math.log(val) / Math.log(0.99);
        double sMin = horiz / v0;
        double gMin = 5.0 * (tMin - sMin);
        boolean up = dy >= -gMin;

        double lo = tMin;
        double hi = Math.min(200.0, tMin + 150.0);

        double yHi = evalY(hi, horiz, v0, up);
        for (int k = 0; k < 6 && !((up && yHi >= dy) || (!up && yHi <= dy)); k++) {
            hi += 50.0;
            yHi = evalY(hi, horiz, v0, up);
        }
        if (Double.isNaN(yHi)) return new Sol(false, 0, 0);

        for (int i = 0; i < 28; i++) {
            double mid = (lo + hi) * 0.5;
            double yMid = evalY(mid, horiz, v0, up);
            if (up) {
                if (yMid >= dy) hi = mid; else lo = mid;
            } else {
                if (yMid <= dy) hi = mid; else lo = mid;
            }
        }

        double t = hi;
        double S = (1.0 - Math.pow(0.99, t)) / 0.01;
        double vS = v0 * S;
        double cos = Math.min(1.0, horiz / vS);
        double sinAbs = Math.sqrt(Math.max(0.0, 1.0 - cos * cos));
        double sin = up ? sinAbs : -sinAbs;

        return new Sol(true, (float) (-Math.toDegrees(Math.atan2(sin, cos))), t);
    }

    private static double evalY(double t, double horiz, float v0, boolean up) {
        double S = (1.0 - Math.pow(0.99, t)) / 0.01;
        double vS = v0 * S;
        if (vS < horiz) return up ? -1e9 : 1e9;
        double cos = Math.min(1.0, horiz / vS);
        double sinAbs = Math.sqrt(Math.max(0.0, 1.0 - cos * cos));
        double sin = up ? sinAbs : -sinAbs;
        return vS * sin - 5.0 * (t - S);
    }

    // ================= HUD =================

    private static void renderHud(GuiGraphicsExtractor g, DeltaTracker tick) {
        if (!hudVisible) return;
        Mi
