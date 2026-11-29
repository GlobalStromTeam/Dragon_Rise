package com.redabysslucia.dragonrise_reforge.client;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.util.AdvancedDriving;
import com.redabysslucia.dragonrise_reforge.util.VehiclePowertrain;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 高级模式的客户端部分：按键拦截 + Shift/Ctrl 换挡。
 *
 * <p>为什么单独一个类：{@link AdvancedDriving} 会被服务端的
 * {@code VehiclePowertrain} / 网络包调用，绝不能碰 {@code net.minecraft.client.*}。
 */
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = com.redabysslucia.dragonrise_reforge.Dragonrise_reforge.MODID,
        value = Dist.CLIENT)
public final class AdvancedDrivingClient {

    /** SBW 输入位：Ctrl 加力 */
    private static final int BIT_SPRINT = 256;
    /** SBW 输入位：down（Shift），sbw_addition 的慢速模式读它 */
    private static final int BIT_DOWN = 32;
    /** SBW 输入位：前进（W） */
    private static final int BIT_FORWARD = 4;
    /** SBW 输入位：倒退（S） */
    private static final int BIT_BACK = 8;
    /** SBW 输入位：up —— trackEngine 里 {@code power *= 0.6}，是最硬的刹车位 */
    private static final int BIT_UP = 16;

    /** 两次换挡之间的最短间隔（tick）：0.3 s，连点也最多一秒三挡 */
    private static final int SHIFT_COOLDOWN_TICKS = 6;

    private static boolean prevShiftDown;
    private static boolean prevCtrlDown;
    private static int lastVehicleId = Integer.MIN_VALUE;
    private static int shiftCooldown;

    private AdvancedDrivingClient() {
    }

    /**
     * 改写发给服务端的输入位：高级模式生效时清掉 Ctrl（sprint）与 Shift（down），
     * 原版加力和 addon 慢速模式就此失效，两个键完全由我们接管。
     */
    public static short filterKeys(short keys) {
        if (!AdvancedDriving.isActive()) {
            return keys;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(mc.player.getVehicle() instanceof VehicleEntity vehicle)) {
            return keys;
        }
        EngineType type = vehicle.computed().getEngineType();
        if (type != EngineType.TRACK && type != EngineType.WHEEL) {
            return keys;
        }
        keys = (short) (keys & ~BIT_SPRINT & ~BIT_DOWN);

        int slot = AdvancedDriving.manualSlot(vehicle);
        if (slot != AdvancedDriving.SLOT_NONE) {
            // 手动模式：S 只当刹车，不再产生倒车功率。
            // SBW 里 backInputDown 会把 power 压成负值（倒车），所以先摘掉 bit8，
            // 再把按下的 S 转成 up 位 —— trackEngine 里 up 是 power *= 0.6 的硬刹车。
            boolean brakePressed = (keys & BIT_BACK) != 0;
            keys = (short) (keys & ~BIT_BACK);
            if (brakePressed) {
                keys |= BIT_UP;
            }

            // R 挡：按 W 才是倒车。N 挡不动——油门照常进 SBW 轰转速，推力由 gearSpeedFactor=0 切掉。
            if (slot == AdvancedDriving.SLOT_REVERSE && (keys & BIT_FORWARD) != 0) {
                keys = (short) (keys & ~BIT_FORWARD);
                keys |= BIT_BACK;
            }
        }
        return keys;
    }

    /** 每客户端 tick 检测 Shift/Ctrl 的按下边沿：Shift 升挡、Ctrl 降挡。 */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options == null || !(mc.player.getVehicle() instanceof VehicleEntity vehicle)) {
            prevShiftDown = false;
            prevCtrlDown = false;
            lastVehicleId = Integer.MIN_VALUE;
            return;
        }
        // 换车：把上一辆的手动挡位丢掉，新车上车时重新锁定当前挡
        if (lastVehicleId != vehicle.getId()) {
            if (lastVehicleId != Integer.MIN_VALUE) {
                AdvancedDriving.forget(lastVehicleId);
            }
            lastVehicleId = vehicle.getId();
        }

        // 用 InputConstants 读原生按键状态：KeyMapping#isDown 在 1.20.1 不是公开成员
        long window = mc.getWindow().getWindow();
        boolean shift = InputConstants.isKeyDown(window, mc.options.keyShift.getKey().getValue());
        boolean ctrl = InputConstants.isKeyDown(window, mc.options.keySprint.getKey().getValue());
        boolean shiftEdge = shift && !prevShiftDown;
        boolean ctrlEdge = ctrl && !prevCtrlDown;
        prevShiftDown = shift;
        prevCtrlDown = ctrl;

        if (!AdvancedDriving.isActive()) {
            return;
        }
        EngineType type = vehicle.computed().getEngineType();
        if (type != EngineType.TRACK && type != EngineType.WHEEL) {
            return;
        }

        // 刚进入高级模式（还没记录过挡位）→ 用当前自动挡位锁定，之后不再自动换挡
        if (AdvancedDriving.rawSlot(vehicle.getId()) == AdvancedDriving.SLOT_NONE) {
            AdvancedDriving.applyShift(vehicle, VehiclePowertrain.instantGear(vehicle));
            return;
        }

        if (shiftCooldown > 0) {
            shiftCooldown--;
        }

        if (shiftEdge) {
            shiftBy(vehicle, +1);
        } else if (ctrlEdge) {
            shiftBy(vehicle, -1);
        }
        pruneAround(mc);
    }

    /**
     * 挡位切一格：<b>序列是 ... 3 2 1 N R</b>。
     * 降到底（1 挡）再降 → N；N 再降 → R；R 再升 → N → 1 挡。
     */
    private static void shiftBy(VehicleEntity vehicle, int delta) {
        if (shiftCooldown > 0) {
            return;
        }
        shiftCooldown = SHIFT_COOLDOWN_TICKS;

        int current = AdvancedDriving.rawSlot(vehicle.getId());
        if (current == AdvancedDriving.SLOT_NONE) {
            current = VehiclePowertrain.instantGear(vehicle);
        }
        AdvancedDriving.applyShift(vehicle, current + delta);
    }

    private static void pruneAround(Minecraft mc) {
        if (mc.level == null) {
            return;
        }
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof VehicleEntity vehicle && vehicle.isRemoved()) {
                AdvancedDriving.forget(vehicle.getId());
            }
        }
    }
}
