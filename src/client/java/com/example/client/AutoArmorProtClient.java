package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

public class AutoArmorProtClient implements ClientModInitializer {

    public static final String MOD_ID = "autoarmorprot";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    // ---------- Auto Armor ----------
    public static boolean armorEnabled = true;
    private static final int[] ARMOR_SLOTS = { 5, 6, 7, 8 };
    private static final int INV_START = 9, INV_END = 44;
    private static final int SWAP_COOLDOWN = 3, MAX_SWAPS = 8;
    private static int swapCooldown = 0, swapsThisOpening = 0;
    private static boolean inventoryWasOpen = false;

    // ---------- AimAssist (PvP) ----------
    public static boolean aimEnabled = false;
    public static boolean aimPredict = true;
    public static int aimPreset = 1; // 0=POUCO, 1=MEDIO, 2=MUITO
    public static final String[] PRESET_NAMES = { "POUCO", "MEDIO", "MUITO" };
    public static int aimSpeed = 3; // 1..5 -> 0.50x a 1.50x

    // ---------- Bow Aimbot ----------
    public static boolean bowEnabled = false;
    public static boolean bowAutoShoot = false;
    public static int bowPreset = 1; // 0=POUCO, 1=MEDIO, 2=MUITO
    public static int bowSpeed = 3; // 1..5 -> 0.50x a 1.50x

    // ---------- Utilitarios PvP ----------
    public static boolean jumpResetEnabled = false;
    public static boolean wTapEnabled = false;
    public static boolean fastPlaceEnabled = false;

    private static KeyMapping keyArmor, keyAim, keyPredict, keyBow, keyAutoShoot;
    private static KeyMapping keyAimPreset, keyAimSpeed, keyBowPreset, keyBowSpeed;
    private static KeyMapping keyMenu;

    private static boolean prevHurt = false;
    private static int jumpKeyTicks = 0;

    private static int prevAttackTicker = 0;
    private static int wTapTicks = 0;
    private static boolean hadForwardDown = false;

    private static Field rightClickDelayField = null;
    private static boolean rightClickFieldSearched = false;

    @Override
    public void onInitializeClient() {
        loadConfig();

        KeyMapping.Category cat = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main"));

        keyArmor = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".armor", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, cat));
        keyAim = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".aim", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, cat));
        keyPredict = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".predict", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, cat));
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

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) return;
            Player player = client.player;

            while (keyArmor.consumeClick()) {
                armorEnabled = !armorEnabled;
                player.sendOverlayMessage(Component.literal(armorEnabled ? "§aAutoArmor: ON" : "§cAutoArmor: OFF"));
                saveConfig();
            }
            while (keyAim.consumeClick()) {
                aimEnabled = !aimEnabled;
                player.sendOverlayMessage(Component.literal(aimEnabled ? "§aAimAssist: ON" : "§cAimAssist: OFF"));
                saveConfig();
            }
            while (keyPredict.consumeClick()) {
                aimPredict = !aimPredict;
                player.sendOverlayMessage(Component.literal(aimPredict ? "§aPredicao: ON" : "§cPredicao: OFF"));
                saveConfig();
            }
            while (keyBow.consumeClick()) {
                bowEnabled = !bowEnabled;
                player.sendOverlayMessage(Component.literal(bowEnabled ? "§aBowAimbot: ON" : "§cBowAimbot: OFF"));
                saveConfig();
            }
            while (keyAutoShoot.consumeClick()) {
                bowAutoShoot = !bowAutoShoot;
                player.sendOverlayMessage(Component.literal(bowAutoShoot ? "§aBow Auto-Shoot: ON" : "§cBow Auto-Shoot: OFF"));
                saveConfig();
            }
            while (keyAimPreset.consumeClick()) {
                aimPreset = (aimPreset + 1) % 3;
                player.sendOverlayMessage(Component.literal("§eForca Aim: " + PRESET_NAMES[aimPreset]));
                saveConfig();
            }
            while (keyAimSpeed.consumeClick()) {
                aimSpeed = (aimSpeed % 5) + 1;
                player.sendOverlayMessage(Component.literal("§bVeloc Aim: " + getAimSpeedText()));
                saveConfig();
            }
            while (keyBowPreset.consumeClick()) {
                bowPreset = (bowPreset + 1) % 3;
                player.sendOverlayMessage(Component.literal("§eForca Bow: " + PRESET_NAMES[bowPreset]));
                saveConfig();
            }
            while (keyBowSpeed.consumeClick()) {
                bowSpeed = (bowSpeed % 5) + 1;
                player.sendOverlayMessage(Component.literal("§bVeloc Bow: " + getBowSpeedText()));
                saveConfig();
            }
            while (keyMenu.consumeClick()) {
                if (client.screen == null) client.setScreen(new ConfigScreen());
            }

            // Aim / Bow / Utilitarios só com a tela fechada
            if (client.screen == null) {
                boolean usingBow = player.isUsingItem() && player.getUseItem().is(Items.BOW);
                if (usingBow && bowEnabled) {
                    tickBowAim(client);
                } else if (aimEnabled) {
                    tickAim(client);
                }

                tickJumpReset(client);
                tickWTap(client);
                tickFastPlace(client);
            } else {
                if (wTapTicks > 0) {
                    wTapTicks = 0;
                    if (hadForwardDown) client.options.keyUp.setDown(true);
                }
                if (jumpKeyTicks > 0) {
                    jumpKeyTicks = 0;
                    client.options.keyJump.setDown(false);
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
            boolean ok;
            if (equipped.isEmpty()) {
                ok = clickSlotReflect(client, containerId, bestSlot, 0, "QUICK_MOVE");
            } else {
                ok = clickSlotReflect(client, containerId, bestSlot, 0, "PICKUP");
                if (ok) ok = clickSlotReflect(client, containerId, armorSlotId, 0, "PICKUP");
                if (ok) ok = clickSlotReflect(client, containerId, bestSlot, 0, "PICKUP");
            }

            if (!ok) return;

            swapCooldown = SWAP_COOLDOWN;
            swapsThisOpening++;
            return;
        }
    }

    private static boolean clickSlotReflect(Minecraft client, int containerId, int slot, int button, String actionName) {
        if (client.gameMode == null || client.player == null) return false;
        try {
            for (Method m : client.gameMode.getClass().getMethods()) {
                Class<?>[] p = m.getParameterTypes();
                if (p.length != 5) continue;
                if (p[0] != int.class || p[1] != int.class || p[2] != int.class) continue;
                if (!p[4].isAssignableFrom(client.player.getClass())) continue;

                Object match = resolveConstant(p[3], actionName);
                if (match != null) {
                    m.invoke(client.gameMode, containerId, slot, button, match, client.player);
                    return true;
                }
            }
        } catch (Exception e) {
            LOGGER.warn("Falha no clickSlotReflect: {}", e.getMessage());
        }
        return false;
    }

    private static Object resolveConstant(Class<?> clazz, String name) {
        if (clazz.isEnum()) {
            for (Object c : clazz.getEnumConstants()) {
                if (((Enum<?>) c).name().equalsIgnoreCase(name)) return c;
            }
            for (Object c : clazz.getEnumConstants()) {
                if (((Enum<?>) c).name().toUpperCase().contains(name.toUpperCase())) return c;
            }
        }
        try {
            for (Field f : clazz.getFields()) {
                if (Modifier.isStatic(f.getModifiers()) && clazz.isAssignableFrom(f.getType())) {
                    if (f.getName().equalsIgnoreCase(name)) return f.get(null);
                }
            }
            for (Field f : clazz.getFields()) {
                if (Modifier.isStatic(f.getModifiers()) && clazz.isAssignableFrom(f.getType())) {
                    if (f.getName().toUpperCase().contains(name.toUpperCase())) return f.get(null);
                }
            }
            for (Field f : clazz.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) && clazz.isAssignableFrom(f.getType())) {
                    f.setAccessible(true);
                    if (f.getName().equalsIgnoreCase(name) || f.getName().toUpperCase().contains(name.toUpperCase())) {
                        return f.get(null);
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static double computeScore(ItemStack stack, Minecraft client) {
        double armor = 0.0, toughness = 0.0;

        ItemAttributeModifiers attr = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (attr != null) {
            for (ItemAttributeModifiers.Entry entry : attr.modifiers()) {
                double amount = entry.modifier().amount();
                if (entry.attribute().value() == Attributes.ARMOR.value()) {
                    armor += amount;
                } else if (entry.attribute().value() == Attributes.ARMOR_TOUGHNESS.value()) {
                    toughness += amount;
                }
            }
        }

        int protection = 0;
        if (client.level != null) {
            var holderOpt = client.level.registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT)
                    .get(Enchantments.PROTECTION);
            if (holderOpt.isPresent()) {
                ItemEnchantments ench = stack.get(DataComponents.ENCHANTMENTS);
                if (ench != null) {
                    protection = ench.getLevel(holderOpt.get());
                }
            }
        }

        return armor + (toughness * 0.5) + (protection * 1.0);
    }

    // ================= AIM ASSIST (PvP + Previsao) =================

    private static Vec3 predictAimPoint(Player target, Player self) {
        Vec3 base = target.getBoundingBox().getCenter();
        if (!aimPredict) return base;

        Vec3 vel = target.getDeltaMovement();
        double dist = Math.sqrt(self.distanceToSqr(target));

        double leadTicks = (dist * 0.12 + 1.5) * getAimSpeedMultiplier();

        double px = base.x + vel.x * leadTicks;
        double py = base.y + vel.y * leadTicks * 0.35;
        double pz = base.z + vel.z * leadTicks;

        double maxLead = 3.5;
        double dlx = px - base.x;
        double dlz = pz - base.z;
        double dHoriz = Math.sqrt(dlx * dlx + dlz * dlz);
        if (dHoriz > maxLead && dHoriz > 0.0001) {
            double scale = maxLead / dHoriz;
            px = base.x + dlx * scale;
            pz = base.z + dlz * scale;
        }

        double dly = Mth.clamp(py - base.y, -1.0, 1.0);
        py = base.y + dly;

        return new Vec3(px, py, pz);
    }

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
            Vec3 t = predictAimPoint(o, player);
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

        Vec3 t = predictAimPoint(best, player);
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

    // ================= BOW AIMBOT (progressivo) =================

    private static void tickBowAim(Minecraft client) {
        Player player = client.player;
        if (player == null || client.level == null) return;

        int useTicks = 72000 - player.getUseItemRemainingTicks();
        if (useTicks < 20) return;
        float v0 = 3.0f;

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
            if (fov < bestFov) {
                bestFov = fov;
                best = o;
            }
        }
        if (best == null) return;

        Vec3 vel = best.getDeltaMovement();
        Vec3 base = best.getBoundingBox().getCenter();
        double px = base.x, py = base.y, pz = base.z;
        float finalYaw = player.getYRot();
        float finalPitch = player.getXRot();
        boolean solved = false;
        double flightTicks = 0;

        for (int iter = 0; iter < 2; iter++) {
            double dx = px - eye.x;
            double dy = py - (eye.y - 0.1);
            double dz = pz - eye.z;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            if (horiz < 0.5) return;

            Sol sol = solveBowDiscrete(horiz, dy, v0);
            if (!sol.valid) return;

            finalYaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0f;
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
        player.setXRot(Mth.clamp(player.getXRot() + Mth.clamp(dpitch * smooth, -maxStep, maxStep), -90.0f, 90.0f));

        if (bowAutoShoot && useTicks >= 20) {
            float errYaw = Math.abs(Mth.wrapDegrees(finalYaw - player.getYRot()));
            float errPitch = Math.abs(finalPitch - player.getXRot());
            if (errYaw <= 4.0f && errPitch <= 4.0f) {
                releaseBow(client, player);
            }
        }
    }

    private static void releaseBow(Minecraft client, Player player) {
        if (client.gameMode == null || player == null) return;
        try {
            for (Method m : client.gameMode.getClass().getMethods()) {
                if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == Player.class) {
                    String name = m.getName().toLowerCase();
                    if (name.contains("release") || name.contains("stopuse") || name.contains("releaseuse")) {
                        m.invoke(client.gameMode, player);
                        return;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        try {
            Method rel = Player.class.getMethod("releaseUsingItem");
            rel.invoke(player);
        } catch (Exception ignored) {
        }
    }

    private record Sol(boolean valid, float pitch, double ticks) {}

    private static Sol solveBowDiscrete(double horiz, double dy, float v0) {
        if (horiz < 0.1) horiz = 0.1;

        for (int t = 1; t <= 120; t++) {
            double S = (1.0 - Math.pow(0.99, t)) / 0.01;
            double vx0 = horiz / S;
            if (vx0 > v0) continue;

            double vy0 = (dy + 5.0 * (t - S)) / S;
            double vReqSq = vx0 * vx0 + vy0 * vy0;
            if (vReqSq <= v0 * v0) {
                float pitchDeg = (float) (-Math.toDegrees(Math.atan2(vy0, vx0)));
                return new Sol(true, pitchDeg, t);
            }
        }
        return new Sol(false, 0, 0);
    }

    private static void tickJumpReset(Minecraft client) {
        if (!jumpResetEnabled || client.player == null) return;
    }

    private static void tickWTap(Minecraft client) {
        if (!wTapEnabled || client.player == null) return;
    }

    private static void tickFastPlace(Minecraft client) {
        if (!fastPlaceEnabled || client.player == null) return;
    }

    public static class ConfigScreen extends Screen {
        public ConfigScreen() {
            super(Component.literal("AutoArmor + Aim Client"));
        }

        @Override
        protected void init() {
            int bw = 145, bh = 18;
            int cx = this.width / 2;
            int leftX = cx - bw - 6;
            int rightX = cx + 6;
            int y0 = this.height / 2 - 70;
            int gap = 22;

            addRenderableWidget(Button.builder(
                    Component.literal("AimAssist [J]: " + (aimEnabled ? "§aON" : "§cOFF")),
                    b -> { aimEnabled = !aimEnabled; saveConfig(); rebuildWidgets(); }
            ).bounds(leftX, y0, bw, bh).build());

            addRenderableWidget(Button.builder(
                    Component.literal("Predicao [P]: " + (aimPredict ? "§aON" : "§cOFF")),
                    b -> { aimPredict = !aimPredict; saveConfig(); rebuildWidgets(); }
            ).bounds(leftX, y0 + gap, bw, bh).build());

            addRenderableWidget(Button.builder(
                    Component.literal("Forca Aim [L]: §e" + PRESET_NAMES[aimPreset]),
                    b -> { aimPreset = (aimPreset + 1) % 3; saveConfig(); rebuildWidgets(); }
            ).bounds(leftX, y0 + gap * 2, bw, bh).build());

            addRenderableWidget(Button.builder(
                    Component.literal("Veloc Aim [O]: §b" + getAimSpeedText()),
                    b -> { aimSpeed = (aimSpeed % 5) + 1; saveConfig(); rebuildWidgets(); }
            ).bounds(leftX, y0 + gap * 3, bw, bh).build());

            addRenderableWidget(Button.builder(
                    Component.literal("AutoArmor [H]: " + (armorEnabled ? "§aON" : "§cOFF")),
                    b -> { armorEnabled = !armorEnabled; saveConfig(); rebuildWidgets(); }
            ).bounds(leftX, y0 + gap * 4, bw, bh).build());

            addRenderableWidget(Button.builder(
                    Component.literal("BowAimbot [B]: " + (bowEnabled ? "§aON" : "§cOFF")),
                    b -> { bowEnabled = !bowEnabled; saveConfig(); rebuildWidgets(); }
            ).bounds(rightX, y0, bw, bh).build());

            addRenderableWidget(Button.builder(
                    Component.literal("AutoShoot [R]: " + (bowAutoShoot ? "§aON" : "§cOFF")),
                    b -> { bowAutoShoot = !bowAutoShoot; saveConfig(); rebuildWidgets(); }
            ).bounds(rightX, y0 + gap, bw, bh).build());

            addRenderableWidget(Button.builder(
                    Component.literal("Forca Bow [U]: §e" + PRESET_NAMES[bowPreset]),
                    b -> { bowPreset = (bowPreset + 1) % 3; saveConfig(); rebuildWidgets(); }
            ).bounds(rightX, y0 + gap * 2, bw, bh).build());

            addRenderableWidget(Button.builder(
                    Component.literal("Veloc Bow [I]: §b" + getBowSpeedText()),
                    b -> { bowSpeed = (bowSpeed % 5) + 1; saveConfig(); rebuildWidgets(); }
            ).bounds(rightX, y0 + gap * 3, bw, bh).build());

            addRenderableWidget(Button.builder(
                    Component.literal("§cFechar [ESC]"),
                    b -> onClose()
            ).bounds(rightX, y0 + gap * 4, bw, bh).build());
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            graphics.fill(0, 0, this.width, this.height, 0x99000000);

            int pw = 330, ph = 200;
            int px = this.width / 2 - pw / 2;
            int py = this.height / 2 - ph / 2;

            graphics.fill(px, py, px + pw, py + ph, 0xEE0F141A);
            graphics.fill(px, py, px + pw, py + 24, 0xEE1B2636);
            graphics.fill(px, py + ph - 20, px + pw, py + ph, 0xEE1B2636);

            String title = "AUTO ARMOR + AIM CLIENT";
            graphics.text(this.font, title, this.width / 2 - this.font.width(title) / 2, py + 8, 0xFF55FFFF);
            graphics.text(this.font, "§7Aim / PvP", px + 14, py + 32, 0xFFFFFFFF);
            graphics.text(this.font, "§7Arco / Bow", px + 174, py + 32, 0xFFFFFFFF);
            String footer = "§7[K] Abrir/Fechar  |  Configuracoes salvas automaticamente";
            graphics.text(this.font, footer, this.width / 2 - this.font.width(footer) / 2, py + ph - 14, 0xFFAAAAAA);

            super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void onClose() {
            saveConfig();
            super.onClose();
        }
    }

    public static float getAimRange() { return switch (aimPreset) { case 0 -> 5.0f; case 2 -> 8.0f; default -> 6.5f; }; }
    public static float getAimMaxFov() { return switch (aimPreset) { case 0 -> 8.0f; case 2 -> 25.0f; default -> 15.0f; }; }
    public static float getAimBaseSmooth() { return switch (aimPreset) { case 0 -> 0.25f; case 2 -> 0.60f; default -> 0.40f; }; }
    public static float getAimBaseMaxStep() { return switch (aimPreset) { case 0 -> 2.5f; case 2 -> 8.0f; default -> 4.5f; }; }
    public static float getAimSpeedMultiplier() { return 0.5f + 0.25f * (aimSpeed - 1); }
    public static String getAimSpeedText() { return String.format("%.2fx", getAimSpeedMultiplier()); }

    public static float getBowRange() { return switch (bowPreset) { case 0 -> 45.0f; case 2 -> 110.0f; default -> 75.0f; }; }
    public static float getBowMaxFov() { return switch (bowPreset) { case 0 -> 8.0f; case 2 -> 35.0f; default -> 18.0f; }; }
    public static float getBowBaseSmooth() { return switch (bowPreset) { case 0 -> 0.35f; case 2 -> 0.80f; default -> 0.55f; }; }
    public static float getBowBaseMaxStep() { return switch (bowPreset) { case 0 -> 15.0f; case 2 -> 45.0f; default -> 30.0f; }; }
    public static float getBowSpeedMultiplier() { return 0.5f + 0.25f * (bowSpeed - 1); }
    public static String getBowSpeedText() { return String.format("%.2fx", getBowSpeedMultiplier()); }

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("autoarmorprot.properties");
    }

    public static void saveConfig() {
        try {
            Properties p = new Properties();
            p.setProperty("armor_enabled_v2", String.valueOf(armorEnabled));
            p.setProperty("aim", String.valueOf(aimEnabled));
            p.setProperty("aim_predict", String.valueOf(aimPredict));
            p.setProperty("bow", String.valueOf(bowEnabled));
            p.setProperty("autoshoot", String.valueOf(bowAutoShoot));
            p.setProperty("aimPreset", String.valueOf(aimPreset));
            p.setProperty("aimSpeed", String.valueOf(aimSpeed));
            p.setProperty("bowPreset", String.valueOf(bowPreset));
            p.setProperty("bowSpeed", String.valueOf(bowSpeed));

            Path path = configPath();
            Files.createDirectories(path.getParent());
            try (BufferedWriter w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                p.store(w, "AutoArmorProt");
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

            armorEnabled = Boolean.parseBoolean(p.getProperty("armor_enabled_v2", "true"));
            aimEnabled = Boolean.parseBoolean(p.getProperty("aim", "false"));
            aimPredict = Boolean.parseBoolean(p.getProperty("aim_predict", "true"));
            bowEnabled = Boolean.parseBoolean(p.getProperty("bow", "false"));
            bowAutoShoot = Boolean.parseBoolean(p.getProperty("autoshoot", "false"));
            aimPreset = Mth.clamp(Integer.parseInt(p.getProperty("aimPreset", "1")), 0, 2);
            aimSpeed = Mth.clamp(Integer.parseInt(p.getProperty("aimSpeed", "3")), 1, 5);
            bowPreset = Mth.clamp(Integer.parseInt(p.getProperty("bowPreset", "1")), 0, 2);
            bowSpeed = Mth.clamp(Integer.parseInt(p.getProperty("bowSpeed", "3")), 1, 5);
        } catch (Exception ignored) {
        }
    }
}
