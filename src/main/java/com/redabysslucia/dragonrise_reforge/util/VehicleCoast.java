package com.redabysslucia.dragonrise_reforge.util;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 滑行（溜车）：松开油门后保住动量，让坦克能靠惯性继续走、上大坡上不去时自然会往回滑。
 *
 * <p>SBW 的速度模型是"把当前速度拉向 {@code POWER × MaxForwardSpeedRate}"，
 * 松油门后 POWER 衰减到 0，车速就被拽向 0 —— 于是完全没有惯性，像被人踩了刹车。
 * 这里在每个服务端 tick 的末尾做一次后处理：**只在松油门时**把水平速度兜回
 * "上一 tick × {@link #COAST_DRAG}}"，因此每 tick 只会掉 0.4%，而不是被 SBW 一口气吃掉。
 *
 * <p>三个必须的闸门：
 * <ul>
 *   <li>**任何驾驶输入都不补**：SBW 刹车时 POWER 会掉到 0，只看油门会把刹车当成滑行并把它抵消掉
 *       （"刹车失灵"就是这么来的）。这里读同步的 {@code forward / back / up / down} 四个方向——
 *       sbw_addition 的"快速刹车"用的是 bit 16（{@code upInputDown}），少看一个方向就照样失效；</li>
 *   <li>**坡上不补**：坡度超过 {@link #SLOPE_CUTOFF} 直接放手，让 SBW 的重力把车拽住——
 *       这样上不去的陡坡才会"停下来再往回溜"，而不是被我们用惯性硬推上去；</li>
 *   <li>**碰撞不补**：{@code horizontalCollision} 为真说明撞墙/卡住，补速度会把人推进方块；</li>
 *   <li>**水里不补**：涉水时 SBW 有浮力与流体阻力，不接管。</li>
 * </ul>
 */
public final class VehicleCoast {

    /** 低于这个油门视为"松油门滑行" */
    private static final double COASTING_POWER = 0.05;
    /** 每 tick 保留多少：0.004 = 每 tick 掉 0.4%，每秒约 8% */
    private static final double COAST_DRAG = 0.004;
    /** 低于这个速度（格/tick，约 1.5 km/h）不再兜底，让它自然停下 */
    private static final double MIN_COAST_SPEED = 0.0208;
    /** 坡度的绝对值超过这个值就不接管（2% 以上算坡） */
    private static final double SLOPE_CUTOFF = 0.02;

    private static final Map<VehicleEntity, double[]> LAST = new WeakHashMap<>();

    private VehicleCoast() {
    }

    public static void tick(VehicleEntity vehicle) {
        EngineType type = vehicle.computed().getEngineType();
        if (type != EngineType.TRACK && type != EngineType.WHEEL) {
            return;
        }

        Vec3 motion = vehicle.getDeltaMovement();
        double horiz = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
        double[] last = LAST.computeIfAbsent(vehicle, key -> new double[]{0.0});

        boolean coasting = Math.abs(vehicle.getPower()) < COASTING_POWER;
        // 任何驾驶输入都必须让路：SBW 刹车时 POWER 会掉到 0，只靠 power 判断会把刹车当成滑行，
        // 然后每 tick 把速度兜回来 —— 表现就是"刹车失灵"。
        //
        // 必须四个方向全看：sbw_addition 的"快速刹车"（QuickDriveBridge）不走 S 键，
        // 它把方向位清掉后置的是 **bit 16 = upInputDown**（SBW processInput 的映射见下），
        // 只看 forward/back 会把这种刹车当成滑行，照样抵消。
        //   bit 4  → forwardInputDown
        //   bit 8  → backInputDown
        //   bit 16 → upInputDown      ← sbw_addition 的快速刹车钳位在这里
        //   bit 32 → downInputDown
        boolean driverInput = vehicle.forwardInputDown() || vehicle.backInputDown()
                || vehicle.upInputDown() || vehicle.downInputDown();
        // 不用 onGround() 当闸门：SBW 的载具用自定义 OBB 碰撞，这个标记不一定维护，
        // 一旦恒为 false 整个滑行就永远不会生效。只用"撞到东西"和"在水里"两个明确信号。
        boolean blocked = vehicle.horizontalCollision || vehicle.isInWater();
        boolean onSlope = Math.abs(VehiclePowertrain.slope(vehicle)) > SLOPE_CUTOFF;

        // 顿挫窗口内让路：否则滑行补偿会把刚削掉的速度又兜回来，顿挫等于白做
        boolean jolting = VehicleShiftJolt.isJolting(vehicle);

        if (!coasting || driverInput || blocked || onSlope || jolting
                || horiz < MIN_COAST_SPEED || last[0] < MIN_COAST_SPEED) {
            last[0] = horiz;
            return;
        }

        double keep = last[0] * (1.0 - COAST_DRAG);
        if (horiz < keep) {
            double scale = keep / horiz;
            vehicle.setDeltaMovement(motion.x * scale, motion.y, motion.z * scale);
            vehicle.hurtMarked = true;
            last[0] = keep;
        } else {
            last[0] = horiz;
        }
    }
}
