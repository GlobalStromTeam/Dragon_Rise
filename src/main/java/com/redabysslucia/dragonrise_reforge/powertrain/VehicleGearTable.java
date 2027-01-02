package com.redabysslucia.dragonrise_reforge.powertrain;

import com.redabysslucia.dragonrise_reforge.toolgun.Tuning;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.google.common.collect.MapMaker;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

/**
 * 每挡的手动参考速度 / 转速表（数据驱动）。
 *
 * <p>在车辆数据的 {@code EngineInfo} 对象内写入：
 * <pre>
 *   "EngineAudio": {
 *     "max_rpm": 7000,                          // 整体红线（硬上限，可选，缺省用 spec 的 max_rpm）
 *     "gears": [
 *       { "top_speed": 12.6, "shift_rpm": 5200, "torque": 1.15, "rpm_rate": 1.0 },
 *       { "top_speed": 25.2, "shift_rpm": 6100, "torque": 1.00, "rpm_rate": 0.8 },
 *       ...
 *     ]
 *   }
 * </pre>
 *
 * <ul>
 *   <li><b>top_speed</b>：这一挡的参考换挡速度（km/h）；</li>
 *   <li><b>shift_rpm</b>：到 top_speed 时的转速 —— <b>最佳换挡转速</b>。
 *       实际转速可以超过它（惯性、手动挂低挡），超过太久会磨损发动机；</li>
 *   <li><b>torque</b>：这一挡的扭矩系数（影响拖挡判定），省略时按转速与车速之比推算；</li>
 *   <li><b>rpm_rate</b>：这一挡的转速响应速度（到达转速的时间），默认 1.0 —— 越大越快。</li>
 * </ul>
 * 数组长度就是挡数。{@code max_rpm} 也接受作为 {@code shift_rpm} 的别名（旧数据兼容）。
 */
public final class VehicleGearTable {

    /** 一挡的定义 */
    public record Entry(float topSpeed, float shiftRpm, float torque, float rpmRate) {
        /** 这一挡每 1 km/h 对应多少转。 */
        public float rpmPerKmh() {
            return shiftRpm / Math.max(0.5f, topSpeed);
        }
    }

    private VehicleGearTable() {
    }

    private record Tables(int revision, PowertrainSpec spec,
                          double forwardTop, double reverseTop,
                          Entry[] forward, Entry[] reverse) {}

    private static final java.util.Map<VehicleEntity, Tables> TABLES = new MapMaker().weakKeys().makeMap();

    public static Entry[] of(VehicleEntity vehicle) {
        return of(vehicle, false);
    }

    public static Entry[] current(VehicleEntity vehicle) {
        return of(vehicle, VehiclePowertrain.isReverse(vehicle));
    }

    /** 实体实例分开缓存，数据重载或升级改变速率后重建。 */
    public static Entry[] of(VehicleEntity vehicle, boolean reverse) {
        int revision = PowertrainSpecLoader.revision();
        var spec = VehiclePowertrain.specFor(vehicle);
        double forwardTop = VehiclePowertrain.topKmh(vehicle);
        double reverseTop = VehiclePowertrain.reverseTopKmh(vehicle);
        Tables tables = TABLES.get(vehicle);
        if (tables == null || tables.revision != revision || tables.spec != spec
                || tables.forwardTop != forwardTop || tables.reverseTop != reverseTop) {
            ResourceLocation id = EntityType.getKey(vehicle.getType());
            var tuning = Tuning.of(vehicle);
            var raw = tuning == null ? spec : VehiclePowertrain.originalSpec(vehicle);
            var forward = build(id, false, raw.forwardGears(), forwardTop, spec.maxRpm());
            var backward = build(id, true, raw.reverseGears(), reverseTop, spec.maxRpm());
            tables = new Tables(revision, spec, forwardTop, reverseTop,
                    tuning == null ? forward : tuning.gears(false,forward,spec.forwardGears(),forwardTop),
                    tuning == null ? backward : tuning.gears(true,backward,spec.reverseGears(),reverseTop));
            TABLES.put(vehicle, tables);
        }
        return reverse ? tables.reverse : tables.forward;
    }

    public static void invalidate(VehicleEntity vehicle) { TABLES.remove(vehicle); }

    public static Entry[] build(ResourceLocation id, boolean reverse, int count, double top, float maxRpm) {
        Entry[] table = PowertrainSpecLoader.gearTable(id, reverse);
        if (table == null) {
            int gears = Math.max(1, count);
            float[] ratios = reverse ? null : PowertrainSpecLoader.ratios(id);
            table = new Entry[gears];
            for (int i = 0; i < gears; i++) {
                double speed = ratios != null && ratios.length == gears && ratios[i] > 0
                        ? top * ratios[gears - 1] / ratios[i] : top * (i + 1) / gears;
                table[i] = new Entry((float) Math.min(speed, top), maxRpm, 0f, 1f);
            }
        }
        return resolveTorque(table);
    }

    /**
     * 补全没写的 torque。
     *
     * <p>依据是这一挡的「齿比」{@link Entry#rpmPerKmh()} = {@code shift_rpm / top_speed}：
     * 齿比越大（低挡、高转换挡）该挡越有劲，扭矩也就越大。以**最高挡为 1.0** 做锚点：
     * <pre>
     *   torque = clamp( (rpmPerKmh_i / rpmPerKmh_最高挡) ^ 0.25 , 0.3 , 3.0 )
     * </pre>
     * 指数 0.25 用来压缩跨度（真实齿比差能有 4~10 倍，开方太陡）。
     * 写了 {@code torque} 的挡位原样保留，只补没写的。
     */
    private static Entry[] resolveTorque(Entry[] table) {
        float lastPerKmh = table[table.length - 1].rpmPerKmh();
        if (!(lastPerKmh > 0f)) {
            lastPerKmh = 1f;
        }

        boolean need = false;
        for (Entry entry : table) {
            if (entry.torque() <= 0f) {
                need = true;
                break;
            }
        }
        if (!need) {
            return table;
        }

        Entry[] out = new Entry[table.length];
        for (int i = 0; i < table.length; i++) {
            Entry entry = table[i];
            float torque = entry.torque();
            if (torque <= 0f) {
                double ratio = entry.rpmPerKmh() / lastPerKmh;
                torque = (float) Math.pow(Math.max(0.05, ratio), 0.25);
                torque = Math.max(0.3f, Math.min(3.0f, torque));
            }
            out[i] = new Entry(entry.topSpeed(), entry.shiftRpm(), torque, entry.rpmRate());
        }
        return out;
    }

    /** 当前挡位的定义（越界自动夹取）。 */
    public static Entry at(Entry[] table, int gear) {
        int index = Math.max(0, Math.min(table.length - 1, gear));
        return table[index];
    }

}
