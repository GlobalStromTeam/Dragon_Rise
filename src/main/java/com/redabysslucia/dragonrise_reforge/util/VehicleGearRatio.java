package com.redabysslucia.dragonrise_reforge.util;

import com.redabysslucia.dragonrise_reforge.powertrain.VehiclePowertrain;
import com.redabysslucia.dragonrise_reforge.powertrain.PowertrainSpec;
import com.redabysslucia.dragonrise_reforge.powertrain.PowertrainSpecLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;

import java.util.HashMap;
import java.util.Map;

/**
 * 旧齿比模型，仅保留原有接口。当前选挡和转速计算统一使用 powertrain 包的 VehicleGearTable。
 *
 * <p>这是从 MachineMax 抄过来的核心模型 —— 转速不再是"人造的挡内进度曲线"，而是齿比的直接结果：
 * <ul>
 *   <li>升挡 → 齿比变小 → 同车速转速按比值下降（天然落差）；</li>
 *   <li>降挡 → 齿比变大 → 转速被拉高（天然补油）；</li>
 *   <li>每个挡的顶速 = 红线转速 / (k × 该挡齿比)（天然限速）。</li>
 * </ul>
 *
 * <p>齿比来源优先级：
 * <ol>
 *   <li>载具 JSON 的 {@code EngineAudio.ratios}（可选 {@code final_ratio}）；</li>
 *   <li>按 {@link PowertrainSpec#forwardGears()} 自动生成等比齿比，末挡对齐该车顶速。</li>
 * </ol>
 * 等比兜底默认 {@link #DEFAULT_STEP} = 1.35（相邻挡掉转 26%）。
 */
@Deprecated(forRemoval = false)
public final class VehicleGearRatio {

    /** 兜底等比间隔：1.35 → 升挡掉转 26% */
    public static final float DEFAULT_STEP = 1.35f;

    /**
     * 挡位驱动余量：稳态车速比该挡升挡点高 30%。
     *
     * <p>SBW 的速度是**渐近逼近**稳态的，如果稳态刚好等于升挡点，车会越接近越慢、
     * 永远差一点点才升挡 —— 体感就是"提速很慢"。留 30% 余量让整段都有力。
     */
    private static final float SPEED_HEADROOM_LOW = 1.35f;
    /** 最高挡的驱动余量（越小越不容易在挡位边界抖动） */
    private static final float SPEED_HEADROOM_HIGH = 1.10f;

    /** 齿比上限/下限，防止 JSON 写坏 */
    private static final float MIN_RATIO = 0.2f;
    private static final float MAX_RATIO = 50f;

    private static final Map<ResourceLocation, float[]> CACHE = new HashMap<>();

    private VehicleGearRatio() {
    }

    /**
     * 该车的齿比数组（下标 0 = 1 挡，越往后越小）。
     * 长度恒等于 {@code spec.forwardGears()}。
     */
    public static float[] of(VehicleEntity vehicle) {
        ResourceLocation id = EntityType.getKey(vehicle.getType());
        float[] ratios = fromJson(id);
        if (ratios != null) {
            return ratios;
        }
        return fallback(VehiclePowertrain.specFor(vehicle));
    }

    private static float[] fromJson(ResourceLocation id) {
        return PowertrainSpecLoader.ratios(id);
    }

    /** 等比兜底：末挡 = 1.0，往前每挡 ×1.35。 */
    public static float[] fallback(PowertrainSpec spec) {
        int gears = Math.max(1, spec.forwardGears());
        float[] ratios = new float[gears];
        float value = 1f;
        for (int i = gears - 1; i >= 0; i--) {
            ratios[i] = value;
            value *= DEFAULT_STEP;
        }
        return ratios;
    }

    /**
     * 标定系数 k：让末挡在整车顶速时正好压到红线。
     * <pre>k = maxRpm / (topKmh × ratios[last])</pre>
     */
    public static float k(VehicleEntity vehicle) {
        PowertrainSpec spec = VehiclePowertrain.specFor(vehicle);
        float[] ratios = of(vehicle);
        float top = (float) Math.max(1.0, VehiclePowertrain.topKmh(vehicle));
        float last = Math.max(MIN_RATIO, Math.min(MAX_RATIO, ratios[ratios.length - 1]));
        return spec.maxRpm() / (top * last);
    }

    /** 第 {@code gear} 挡的顶速（km/h）：红线转速对应的车速。 */
    public static double topSpeedOf(VehicleEntity vehicle, int gear) {
        PowertrainSpec spec = VehiclePowertrain.specFor(vehicle);
        float[] ratios = of(vehicle);
        int index = Math.max(0, Math.min(ratios.length - 1, gear));
        float k = k(vehicle);
        if (!Float.isFinite(k) || k <= 0f) {
            return 1.0;
        }
        float value = spec.maxRpm() / (k * Math.max(MIN_RATIO, ratios[index]));
        // 算出来不是有限值就按"挡位表坏了"处理，返回 1 km/h 让上层退化成 1 挡
        return Float.isFinite(value) && value > 0f ? value : 1.0;
    }

    /**
     * 在该车速下应该挂几挡（自动挡用）：**从最低挡往上**找第一个能容下车速的挡。
     *
     * <p>必须是低→高。反过来（高→低）会得到相反的结果：车速 0 时所有挡都"容得下"，
     * 从最高挡开始找就会直接返回最高挡 —— 上车默认挂到 5/6 挡、然后一降挡转速被拉高，
     * 全是这个符号写反造成的。
     */
    public static int gearForSpeed(VehicleEntity vehicle, double absKmh) {
        // 挡位边界用「顶速等分」而不是齿比顶速。
        //
        // 齿比顶速的问题：只要 k / topKmh / ratios 任何一个读到异常值（同步延迟、数据没加载），
        // topSpeedOf 会整体偏移，循环就可能一口气跳过好几个挡 —— 1 挡红线时直接落到 5 挡。
        // 等分边界是纯算术，只有车速一个输入，最多跨一挡，永远不会跳。
        //
        // 转速仍然走齿比（换挡落差真实），只是"什么时候换挡"用等分判断。
        PowertrainSpec spec = VehiclePowertrain.specFor(vehicle);
        int gears = Math.max(1, spec.forwardGears());
        double span = Math.max(1.0, VehiclePowertrain.topKmh(vehicle)) / gears;
        int gear = (int) Math.floor(Math.max(0.0, absKmh) / span);
        return Math.max(0, Math.min(gears - 1, gear));
    }

    /** 当前挡位对应的转速（不含怠速/油门修正，钳在 [怠速, 红线]）。 */
    public static float rpmAt(VehicleEntity vehicle, double absKmh, int gear) {
        PowertrainSpec spec = VehiclePowertrain.specFor(vehicle);
        return Math.max(spec.idleRpm(), Math.min(spec.maxRpm(), rpmRaw(vehicle, absKmh, gear)));
    }

    /**
     * 纯齿比转速：{@code k × 车速 × 齿比}，**不**做怠速托底。
     * 拖挡判定就靠它 —— 挂高挡跑低速时它会远低于怠速，说明发动机被负载拽住了。
     */
    public static float rpmRaw(VehicleEntity vehicle, double absKmh, int gear) {
        PowertrainSpec spec = VehiclePowertrain.specFor(vehicle);
        float[] ratios = of(vehicle);
        int index = Math.max(0, Math.min(ratios.length - 1, gear));
        float ratio = Math.max(MIN_RATIO, Math.min(MAX_RATIO, ratios[index]));
        return Math.min(spec.maxRpm(), k(vehicle) * (float) absKmh * ratio);
    }

    /** 该挡的限速系数：顶速 / 整车顶速（1 挡最小，末挡 = 1）。 */
    /**
     * 该挡的驱动系数（= 稳态车速 / 整车顶速）。
     *
     * <p>留 {@link #SPEED_HEADROOM} 余量：SBW 的速度是渐近逼近稳态的，
     * 如果稳态刚好等于升挡点，车会越接近越慢、永远差一点点才升挡 —— 体感就是"提速很慢"。
     * 让稳态比升挡点高 30%，整段都有力。
     */
    public static float speedFactorOf(VehicleEntity vehicle, int gear) {
        float[] ratios = of(vehicle);
        int index = Math.max(0, Math.min(ratios.length - 1, gear));
        float last = ratios[ratios.length - 1];

        // 余量按挡位递减：低挡给得多（起步有力），高挡给得少
        // （否则 4 挡 ×1.3 会被 clamp 到 1.0，和 5 挡稳态一样 → 在边界来回抖）
        float gearNorm = ratios.length <= 1 ? 0f : (float) index / (ratios.length - 1);
        float headroom = SPEED_HEADROOM_LOW - (SPEED_HEADROOM_LOW - SPEED_HEADROOM_HIGH) * gearNorm;

        return Math.max(0.05f, Math.min(1f, last / Math.max(MIN_RATIO, ratios[index]) * headroom));
    }

    public static void clear() {
        CACHE.clear();
    }
}
