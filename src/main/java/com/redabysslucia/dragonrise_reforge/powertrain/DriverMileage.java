package com.redabysslucia.dragonrise_reforge.powertrain;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState.Mode;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 采样点仅在本次驾驶会话有效，累计里程随玩家存档和重生保留。 */
final class DriverMileage {
    private static final ResourceLocation ACE_DRIVER = new ResourceLocation(Dragonrise_reforge.MODID, "ace_driver");
    private static final String DISTANCE = Dragonrise_reforge.MODID + ":advanced_driving_distance";
    private static final double TARGET = 1000;

    private Vec3 previous;
    private long previousTick;
    private boolean awarded;

    void tick(ServerPlayer driver, Mode mode, Vec3 position, long gameTime) {
        if (awarded) return;
        Vec3 start = previous;
        long elapsed = gameTime - previousTick;
        previous = mode == Mode.AUTO ? null : position;
        previousTick = gameTime;
        if (previous == null || start == null || elapsed != 1) return;

        // 取车身水平路程，排除驻车微抖和传送造成的大幅跳变。
        double step = Math.hypot(position.x - start.x, position.z - start.z);
        if (!(step >= 0.001 && step <= 8)) return;

        CompoundTag data = driver.getPersistentData();
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        double total = persisted.getDouble(DISTANCE) + step;
        persisted.putDouble(DISTANCE, total);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
        if (total <= TARGET) return;

        var advancement = driver.serverLevel().getServer().getAdvancements().getAdvancement(ACE_DRIVER);
        if (advancement != null) {
            var progress = driver.getAdvancements();
            awarded = progress.getOrStartProgress(advancement).isDone() || progress.award(advancement, "drive");
        }
    }
}
