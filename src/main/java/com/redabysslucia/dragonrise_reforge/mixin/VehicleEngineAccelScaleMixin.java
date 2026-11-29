package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.entity.vehicle.utils.VehicleEngineUtils;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * 放缓载具加速（SBW 原版一脚油门瞬间就逼近目标速度）。
 *
 * <p>SBW 的速度积分（{@code trackEngine} / {@code wheelEngine}）：
 * <pre>
 *   v' = f0 × (v + a × targetSpeed × power)
 *   f0 = 0.54 + 0.25 × |v̂ · view|      // 对齐直行时 0.79
 *   a  = 0.15
 * </pre>
 * 稳态 {@code v∞ = a × f0/(1-f0) × ts}，时间常数 {@code 1/(1-f0)} ≈ 4.8 tick —— 半秒就到位，
 * 所以每个挡位区间一冲而过，换挡看起来像连跳。
 *
 * <p>这里做的是**成对修改**（只改一个会让稳态速度下降）：
 * <pre>
 *   a:  0.15  → 0.09        （加速度 ×0.6）
 *   f0: 0.54  → 0.6124      （摩擦基数抬高，dot=1 时 0.8624）
 * </pre>
 * 新稳态 {@code 0.09 × 0.8624/0.1376 = 0.5643}，和原来**完全一致**（顶速不变），
 * 但时间常数从 4.8 tick 拉到 7.3 tick —— 加速变缓，换挡节奏拉开。
 */
@Mixin(value = VehicleEngineUtils.class, remap = false)
public class VehicleEngineAccelScaleMixin {

    /** 加速度系数：0.15 → 0.09 */
    private static final double ACCEL = 0.09D;
    /** 摩擦基数：0.54 → 0.6124（配合上面的加速度，保持稳态速度不变） */
    private static final float FRICTION = 0.6124F;

    private static boolean logged;

    private static void logOnce() {
        if (!logged) {
            logged = true;
            Dragonrise_reforge.LOGGER.info(
                    "[DR-PHYS] 加速系数已放缓：a=0.15->{}, f0=0.54->{}（稳态顶速不变）",
                    ACCEL, FRICTION);
        }
    }

    @ModifyConstant(method = "trackEngine", constant = @Constant(doubleValue = 0.15D), require = 0, remap = false)
    private static double dragonrise$trackAccel(double original) {
        logOnce();
        return ACCEL;
    }

    @ModifyConstant(method = "trackEngine", constant = @Constant(floatValue = 0.54F), require = 0, remap = false)
    private static float dragonrise$trackFriction(float original) {
        return FRICTION;
    }

    @ModifyConstant(method = "wheelEngine", constant = @Constant(doubleValue = 0.15D), require = 0, remap = false)
    private static double dragonrise$wheelAccel(double original) {
        logOnce();
        return ACCEL;
    }

    @ModifyConstant(method = "wheelEngine", constant = @Constant(floatValue = 0.54F), require = 0, remap = false)
    private static float dragonrise$wheelFriction(float original) {
        return FRICTION;
    }
}
