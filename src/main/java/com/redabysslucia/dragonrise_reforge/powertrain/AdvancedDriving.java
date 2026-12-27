package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.config.DragonriseConfig;
import com.redabysslucia.dragonrise_reforge.powertrain.DrivingState.Mode;
import net.minecraft.world.entity.Entity;

/** 驾驶偏好、服务端强制策略与驾驶席资格。 */
public final class AdvancedDriving {
    private AdvancedDriving() {
    }

    // ------------------------------------------------------------------ 开关

    /**
     * 高速转向限制是否生效：由客户端开关独立控制，**不依赖**高级 / 进阶模式。
     *
     * 在 SBW 生成转向指令时生效。专用服务器可通过策略统一限制。
     */
    public static boolean isHighSpeedSteerLimit() {
        DragonriseConfig.SteerModePolicy policy = steerPolicy();
        if (policy == DragonriseConfig.SteerModePolicy.FORCE_ADVANCED) {
            return true;
        }
        if (policy == DragonriseConfig.SteerModePolicy.FORCE_NORMAL) {
            return false;
        }
        try {
            return DragonriseConfig.CLIENT.highSpeedSteerLimit.get();
        } catch (Exception ignored) {
            return false;
        }
    }

    /** 服务端转向策略。 */
    public static DragonriseConfig.SteerModePolicy steerPolicy() {
        try {
            return DragonriseConfig.SERVER.steerModePolicy.get();
        } catch (Exception ignored) {
            return DragonriseConfig.SteerModePolicy.CLIENT;
        }
    }

    /** 转向设置是否被服务端锁定（锁定时客户端开关置灰）。 */
    public static boolean steerForcedByServer() {
        return steerPolicy() != DragonriseConfig.SteerModePolicy.CLIENT;
    }

    /** 服务端策略是否覆盖客户端。 */
    public static boolean forcedByServer() {
        return policy() != DragonriseConfig.AdvancedModePolicy.AUTO;
    }

    private static DragonriseConfig.AdvancedModePolicy policy() {
        try {
            return DragonriseConfig.SERVER.advancedModePolicy.get();
        } catch (Exception ignored) {
            return DragonriseConfig.AdvancedModePolicy.AUTO;
        }
    }

    public static Mode effective(Mode preference) {
        return switch (policy()) {
            case FORCE_OFF -> Mode.AUTO;
            case FORCE_ON -> Mode.MANUAL;
            case FORCE_HARDCORE -> Mode.HARDCORE;
            case AUTO -> preference;
        };
    }

    /** 只供本地按键和界面读取。服务器的 AUTO 使用驾驶员上报的偏好。 */
    public static Mode clientPreference() {
        try {
            if (!DragonriseConfig.CLIENT.advancedDriving.get()) return Mode.AUTO;
            return DragonriseConfig.CLIENT.hardcoreDriving.get() ? Mode.HARDCORE : Mode.MANUAL;
        } catch (IllegalStateException ignored) {
            return Mode.AUTO;
        }
    }

    public static boolean isActive() {
        return effective(clientPreference()) != Mode.AUTO;
    }

    public static boolean ground(VehicleEntity vehicle) {
        EngineType type = vehicle.computed().getEngineType();
        // Strv 103 使用 WheelChair 底盘。仅让显式配置变速箱的特殊底盘参与驾驶面板。
        return type == EngineType.TRACK || type == EngineType.WHEEL
                || (type == EngineType.WHEELCHAIR && vehicle.computed().getEngineInfo().containsKey("TransmissionType"));
    }

    public static boolean isDriver(VehicleEntity vehicle, Entity player) {
        return player != null && player.isAlive() && player.getVehicle() == vehicle
                && vehicle.isAlive() && !vehicle.isWreck() && ground(vehicle)
                && vehicle.getActiveDriver() == player && vehicle.getSeatIndex(player) == 0;
    }
}
