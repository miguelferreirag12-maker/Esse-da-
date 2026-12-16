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
        if (useTicks < 3) return;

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

        Vec3 eye = player.getEyePo
