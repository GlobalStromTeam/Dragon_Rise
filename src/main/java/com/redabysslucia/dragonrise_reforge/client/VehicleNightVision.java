package com.redabysslucia.dragonrise_reforge.client;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.event.ClientEventHandler;
import com.mojang.blaze3d.platform.InputConstants;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.config.DragonriseConfig;
import com.redabysslucia.dragonrise_reforge.config.DragonriseConfig.NightVisionColor;
import com.redabysslucia.dragonrise_reforge.init.ModKeyMappings;
import com.redabysslucia.dragonrise_reforge.item.armor.NightVisionGogglesItem;
import com.redabysslucia.dragonrise_reforge.mixin.PostChainAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.BitSet;
import java.util.Locale;
import java.util.Map;

/** 车载设备与头戴夜视仪共用一个客户端后处理，均不添加药水效果。 */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID, value = Dist.CLIENT)
public final class VehicleNightVision {
    private static final ResourceLocation EFFECT = new ResourceLocation(Dragonrise_reforge.MODID,
            "shaders/post/vehicle_night_vision.json");

    // 座位自带夜视时优先用车载设备。记录乘坐关系，防止换座或下车后沿用上一个视野。
    private record Source(Entity mount, int seat, NightVisionGogglesItem goggles) {
        int lensCount(Minecraft mc) {
            if (goggles != null) return goggles.lenses();
            return mount instanceof VehicleEntity vehicle && isPilotView(mc, vehicle) ? 1 : 0;
        }
    }

    private record ActiveVision(Source source, NightVisionColor color, int lenses, PostChain effect) {}

    private static Map<ResourceLocation, BitSet> equippedSeats = Map.of();
    private static ActiveVision active;

    private VehicleNightVision() {}

    static Component colorName(NightVisionColor color) {
        return Component.translatable("dragonrise_reforge.night_vision." + color.name().toLowerCase(Locale.ROOT));
    }

    public static void syncSeats(Map<ResourceLocation, BitSet> seats) {
        equippedSeats = Map.copyOf(seats);
        if (active != null && !active.source().equals(currentSource(Minecraft.getInstance()))) {
            disable(Minecraft.getInstance());
        }
    }

    private static Source currentSource(Minecraft mc) {
        var player = mc.player;
        if (mc.level == null || player == null || !player.isAlive() || player.isSpectator()) {
            return null;
        }
        Entity mount = player.getVehicle();
        int seat = -1;
        if (mount instanceof VehicleEntity vehicle) {
            if (!vehicle.isAlive() || vehicle.isWreck()) return null;
            seat = vehicle.getSeatIndex(player);
            BitSet equipped = equippedSeats.get(EntityType.getKey(vehicle.getType()));
            if (seat >= 0 && equipped != null && equipped.get(seat)) {
                return new Source(vehicle, seat, null);
            }
        }
        return player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof NightVisionGogglesItem goggles
                ? new Source(mount, seat, goggles) : null;
    }

    public static boolean matches(InputConstants.Key key) {
        Minecraft mc = Minecraft.getInstance();
        return mc.screen == null && mc.getOverlay() == null && mc.player != null
                && ModKeyMappings.NIGHT_VISION.getKeybind().isActiveAndMatches(key) && currentSource(mc) != null;
    }

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS && matches(InputConstants.getKey(event.getKey(), event.getScanCode()))) {
            toggle(Minecraft.getInstance());
        }
    }

    @SubscribeEvent
    public static void onMouse(InputEvent.MouseButton.Post event) {
        if (event.getAction() == GLFW.GLFW_PRESS && matches(InputConstants.Type.MOUSE.getOrCreate(event.getButton()))) {
            toggle(Minecraft.getInstance());
        }
    }

    private static void toggle(Minecraft mc) {
        Source source = currentSource(mc);
        if (source == null) return;
        if (active != null && active.source().equals(source)) {
            disable(mc);
            mc.player.displayClientMessage(Component.translatable("dragonrise_reforge.night_vision.off"), true);
            return;
        }
        if (applyVision(mc, source)) {
            ClientEventHandler.activeThermalImaging = false;
            mc.player.displayClientMessage(Component.translatable("dragonrise_reforge.night_vision.on",
                    colorName(active.color())), true);
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || active == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (!active.source().equals(currentSource(mc)) || ClientEventHandler.activeThermalImaging) {
            disable(mc);
        } else {
            applyVision(mc, active.source());
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        equippedSeats = Map.of();
        disable(Minecraft.getInstance());
    }

    public static boolean isActive() {
        return active != null;
    }

    public static boolean usesFullScreenLight() {
        // 只有全屏车载夜视能修改光照表，飞行员和头戴镜的圆外不能增亮。
        return active != null && active.lenses() == 0;
    }

    private static boolean isPilotView(Minecraft mc, VehicleEntity vehicle) {
        EngineType engine = vehicle.computed().getEngineType();
        return (engine == EngineType.AIRCRAFT || engine == EngineType.HELICOPTER)
                && vehicle.getSeatIndex(mc.player) == 0 && vehicle.getActiveDriver() == mc.player;
    }

    private static boolean applyVision(Minecraft mc, Source source) {
        var renderer = mc.gameRenderer;
        PostChain current = renderer.currentEffect();
        NightVisionColor color = DragonriseConfig.CLIENT.nightVisionColor.get();
        int lenses = source.lensCount(mc);
        if (active != null && active.source().equals(source) && active.effect() == current
                && active.color() == color && active.lenses() == lenses) return true;

        // 相机切换可能清空后处理。重载资源、切换座位或改色时只更新本模组的参数。
        if (current == null) {
            renderer.loadEffect(EFFECT);
            current = renderer.currentEffect();
        }
        if (current == null || !EFFECT.toString().equals(current.getName())) {
            active = null;
            mc.player.displayClientMessage(Component.translatable("dragonrise_reforge.night_vision.unavailable"), true);
            return false;
        }
        var program = ((PostChainAccessor) current).dr$getPasses().get(0).getEffect();
        var tint = program.safeGetUniform("Tint");
        switch (color) {
            case GREEN -> tint.set(0.34F, 1.0F, 0.40F);
            case BLUE -> tint.set(0.36F, 0.73F, 1.0F);
            case BLACK_WHITE -> tint.set(1.0F, 1.0F, 1.0F);
            case RED -> tint.set(1.0F, 0.32F, 0.24F);
        }
        program.safeGetUniform("LensCount").set((float) lenses);
        program.safeGetUniform("EyeProtection").set(source.goggles() != null ? 1.0F : 0.0F);
        active = new ActiveVision(source, color, lenses, current);
        return true;
    }

    private static void disable(Minecraft mc) {
        var current = mc.gameRenderer.currentEffect();
        if (active != null && current != null && EFFECT.toString().equals(current.getName())) {
            mc.gameRenderer.shutdownEffect();
        }
        active = null;
    }
}
