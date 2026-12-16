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
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemEnchantments;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.lang.reflect.Method;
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
    private static final int INV_START = 9;
    private static final int INV_END = 44;
    private static final int SWAP_COOLDOWN_TICKS = 3;
    private static final int MAX_SWAPS_PER_OPENING = 8;
    private static int swapCooldown = 0;
    private static int swapsThisOpening = 0;
    private static boolean inventoryWasOpen = false;

    // ---------- AimAssist ----------
    public static boolean aimEnabled = false;
    public static boolean bowEnabled = false;
    public static int preset = 1; // 0 = POUCO, 1 = MEDIO, 2 = MUITO
    public static final String[] PRESET_NAMES = { "POUCO", "MEDIO", "MUITO" };
    public static int speedLevel = 3; // 1..5 -> 0.50x ate 1.50x

    // ---------- HUD ----------
    public static boolean hudVisible = true;

    private static KeyMapping keyArmor;
    private static KeyMapping keyAim;
    private static KeyMapping keyBow;
    private static KeyMapping keyPreset;
    private static KeyMapping keySpeed;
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
        keyPreset = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".preset", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, cat));
        keySpeed = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".speed", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, cat));
        keyMenu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key." + MOD_ID + ".menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, cat));

        // HUD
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
            while (keyPreset.consumeClick()) {
                preset = (preset + 1) % 3;
                client.player.sendOverlayMessage(Component.literal("§eForca: " + PRESET_NAMES[preset]));
                saveConfig();
            }
            while (keySpeed.consumeClick()) {
                speedLevel = (speedLevel % 5) + 1;
                client.player.sendOverlayMessage(Component.literal("§bVelocidade: " + getSpeedText()));
                saveConfig();
            }
            while (keyMenu.consumeClick()) {
                if (client.screen == null) client.setScreen(new ConfigScreen());
            }

            if (client.screen != null) return;

            // Bow primeiro
            boolean usingBow = client.player.isUsingItem() && client.player.getUseItem().is(Items.BOW);
            if (usingBow && bowEnabled) {
                tickBowAim(client);
            } else if (aimEnabled) {
                tickAim(client);
            }

            // Auto Armor
            if (swapCooldown > 0) {
                swapCooldown--;
            } else if (armorEnabled) {
                boolean invOpen = client.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen;
                if (!invOpen) {
                    inventoryWasOpen = false;
                    swapsThisOpening = 0;
                } else {
                    if (!inventoryWasOpen) {
                        inventoryWasOpen = true;
                        swapsThisOpening = 0;
                    }
                    if (swapsThisOpening < MAX_SWAPS_PER_OPENING) {
                        tickAutoArmor(client);
                    }
                }
            }
        });
    }

    // ================= AUTO ARMOR =================

    private static void tickAutoArmor(Minecraft client) {
        Player player = client.player;
        if (player == null) return;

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
                clickSlot(client, containerId, bestSlot, 0, "QUICK_MOVE");
            } else {
                clickSlot(client, containerId, bestSlot, 0, "PICKUP");
                clickSlot(client, containerId, armorSlotId, 0, "PICKUP");
                clickSlot(client, containerId, bestSlot, 0, "PICKUP");
            }

            swapCooldown = SWAP_COOLDOWN_TICKS;
            swapsThisOpening++;
            return;
        }
    }

    private static void clickSlot(Minecraft client, int containerId, int slot, int button, String action) {
        if (client.gameMode == null || client.player == null) return;
        try {
            for (Method m : client.gameMode.getClass().getMethods()) {
                if (m.getParameterCount() == 5
                        && m.getParameterTypes()[3].isEnum()
                        && Player.class.isAssignableFrom(m.getParameterTypes()[4])) {
                    Object val = null;
                    for (Object c : m.getParameterTypes()[3].getEnumConstants()) {
                        String name = ((Enum<?>) c).name();
                        if (name.equals(action) || name.contains(action)) {
                            val = c;
                            break;
                        }
                    }
                    if (val != null) {
                        m.invoke(client.gameMode, containerId, slot, button, val, client.player);
                        return;
                    }
                }
            }
        } catch (Exception e) {
            LOGGER.warn("Falha ao clicar slot: {}", e.getMessage());
        }
    }

    private static double computeScore(ItemStack stack, Minecraft client) {
        double armor = 0.0, toughness = 0.0;

        ItemAttributeModifiers attr = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (attr != null) {
            for (ItemAttributeModifiers.Entry entry : attr.modifiers()) {
                double amount = entry.modifier().amount();
                if (entry.attribute().equals(Attributes.ARMOR)) armor += amount;
                else if (entry.attribute().equals(Attributes.ARMOR_TOUGHNESS)) toughness += amount;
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

        double range = getRange();
        AABB box = player.getBoundingBox().inflate(range);

        List<Player> targets = client.level.getEntitiesOfClass(Player.class, box,
                o -> o != player && o.isAlive() && !o.isSpectator() && !o.isInvisible()
                        && player.distanceToSqr(o) <= range * range && player.hasLineOfSight(o));
        if (targets.isEmpty()) return;

        Vec3 eye = player.getEyePosition();
        Player best = null;
        float bestFov = getMaxFov();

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

        float mult = getSpeedMultiplier();
        float smooth = getBaseSmooth() * mult;
        float maxStep = getBaseMaxStep() * mult;

        float dyaw = Mth.wrapDegrees(tyaw - player.getYRot());
        float dpitch = Mth.clamp(tpitch - player.getXRot(), -8.0f, 8.0f);

        player.setYRot(player.getYRot() + Mth.clamp(dyaw * smooth, -maxStep, maxStep));
        player.setXRot(Mth.clamp(player.getXRot() + Mth.clamp(dpitch * smooth, -maxStep, maxStep), -90f, 90f));
    }

    private static void tickBowAim(Minecraft client) {
        Player player = client.player;
        if (player == null || client.level == null) return;

        int useTicks = 72000 - player.getUseItemRemainingTicks();
        float f = useTicks / 20.0f;
        f = (f * f + f * 2.0f) / 3.0f;
        if (f > 1.0f) f = 1.0f;
        float v0 = f * 3.0f;
        if (v0 < 0.5f) return;

        double range = 80.0;
        AABB box = player.getBoundingBox().inflate(range);

        List<Player> targets = client.level.getEntitiesOfClass(Player.class, box,
                o -> o != player && o.isAlive() && !o.isSpectator() && !o.isInvisible()
                        && player.distanceToSqr(o) <= range * range && player.hasLineOfSight(o));
        if (targets.isEmpty()) return;

        Player best = null;
        double bestDist = Double.MAX_VALUE;
        for (Player o : targets) {
            double d2 = player.distanceToSqr(o);
            if (d2 < bestDist) { bestDist = d2; best = o; }
        }
        if (best == null) return;

        Vec3 eye = player.getEyePosition();
        Vec3 t = best.getBoundingBox().getCenter();
        double dx = t.x - eye.x, dy = t.y - (eye.y - 0.1), dz = t.z - eye.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < 0.5) return;

        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
        float pitch = solveBowPitch(horiz, dy, v0);
        if (Float.isNaN(pitch)) return;

        player.setYRot(yaw);
        player.setXRot(Mth.clamp(pitch, -90f, 90f));
    }

    private static float solveBowPitch(double horiz, double dy, float v0) {
        double bestErr = Double.MAX_VALUE;
        float bestPitch = Float.NaN;
        for (int n = 1; n <= 200; n++) {
            double s = (1.0 - Math.pow(0.99, n)) / 0.01;
            double cos = horiz / (v0 * s);
            if (cos > 1.0 || cos < -1.0) continue;
            double sinSq = 1.0 - cos * cos;
            if (sinSq < 0.0) continue;
            double sinAbs = Math.sqrt(sinSq);
            for (int sign = 1; sign >= -1; sign -= 2) {
                double sin = sinAbs * sign;
                double yPred = (v0 * sin) * s - 5.0 * (n - s);
                double err = Math.abs(yPred - dy);
                if (err < bestErr) {
                    bestErr = err;
                    bestPitch = (float) (-Math.toDegrees(Math.atan2(sin, cos)));
                }
            }
        }
        return bestPitch;
    }

    // ================= HUD =================

    private static void renderHud(GuiGraphicsExtractor g, DeltaTracker tick) {
        if (!hudVisible) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        int x = 4, y = 4, w = 175, h = 72;
        g.fill(x, y, x + w, y + h, 0x80000000);

        int ty = y + 4;
        g.text(mc.font, "Armor [H]: " + (armorEnabled ? "§aON" : "§cOFF"), x + 4, ty, 0xFFFFFFFF);
        ty += 12;
        g.text(mc.font, "Aim [J]: " + (aimEnabled ? "§aON" : "§cOFF"), x + 4, ty, 0xFFFFFFFF);
        ty += 12;
        g.text(mc.font, "Bow [B]: " + (bowEnabled ? "§aON" : "§cOFF"), x + 4, ty, 0xFFFFFFFF);
        ty += 12;
        g.text(mc.font, "Forca [L]: §e" + PRESET_NAMES[preset] + " §7| §b" + getSpeedText(), x + 4, ty, 0xFFFFFFFF);
        ty += 12;
        g.text(mc.font, "§7[K] Menu", x + 4, ty, 0xFFFFFFFF);
    }

    // ================= MENU (K) =================

    public static class ConfigScreen extends Screen {
        public ConfigScreen() {
            super(Component.literal("AutoArmor + AimAssist"));
        }

        @Override
        protected void init() {
            int w = 230, h = 20;
            int x = this.width / 2 - w / 2;
            int y = 40;

            addRenderableWidget(Button.builder(
                    Component.literal("AutoArmor [H]: " + (armorEnabled ? "§aON" : "§cOFF")),
                    b -> { armorEnabled = !armorEnabled; saveConfig(); rebuildWidgets(); }
            ).bounds(x, y, w, h).build()); y += 24;

            addRenderableWidget(Button.builder(
                    Component.literal("AimAssist [J]: " + (aimEnabled ? "§aON" : "§cOFF")),
                    b -> { aimEnabled = !aimEnabled; saveConfig(); rebuildWidgets(); }
            ).bounds(x, y, w, h).build()); y += 24;

            addRenderableWidget(Button.builder(
                    Component.literal("BowAimbot [B]: " + (bowEnabled ? "§aON" : "§cOFF")),
                    b -> { bowEnabled = !bowEnabled; saveConfig(); rebuildWidgets(); }
            ).bounds(x, y, w, h).build()); y += 24;

            addRenderableWidget(Button.builder(
                    Component.literal("Forca: §e" + PRESET_NAMES[preset]),
                    b -> { preset = (preset + 1) % 3; saveConfig(); rebuildWidgets(); }
            ).bounds(x, y, w, h).build()); y += 24;

            addRenderableWidget(Button.builder(
                    Component.literal("Velocidade: §b" + getSpeedText()),
                    b -> { speedLevel = (speedLevel % 5) + 1; saveConfig(); rebuildWidgets(); }
            ).bounds(x, y, w, h).build()); y += 24;

            addRenderableWidget(Button.builder(
                    Component.literal("HUD: " + (hudVisible ? "§aON" : "§cOFF")),
                    b -> { hudVisible = !hudVisible; saveConfig(); rebuildWidgets(); }
            ).bounds(x, y, w, h).build()); y += 30;

            addRenderableWidget(Button.builder(
                    Component.literal("Fechar"),
                    b -> onClose()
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
            saveConfig();
            super.onClose();
        }
    }

    // ================= PRESETS =================

    public static float getRange() { return switch (preset) { case 0 -> 5.0f; case 2 -> 8.0f; default -> 6.5f; }; }
    public static float getMaxFov() { return switch (preset) { case 0 -> 8.0f; case 2 -> 25.0f; default -> 15.0f; }; }
    public static float getBaseSmooth() { return switch (preset) { case 0 -> 0.25f; case 2 -> 0.60f; default -> 0.40f; }; }
    public static float getBaseMaxStep() { return switch (preset) { case 0 -> 2.5f; case 2 -> 8.0f; default -> 4.5f; }; }
    public static float getSpeedMultiplier() { return 0.5f + 0.25f * (speedLevel - 1); }
    public static String getSpeedText() { return String.format("%.2fx", getSpeedMultiplier()); }
}
