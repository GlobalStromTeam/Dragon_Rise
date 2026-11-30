package com.redabysslucia.dragonrise_reforge.util;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.client.audio.VehicleAudioSpec;
import com.redabysslucia.dragonrise_reforge.client.audio.VehicleAudioSpecLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;

/**
 * 每挡的速度 / 转速表（数据驱动）。
 *
 * <p>开发者直接在载具 JSON 里写：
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
 *   <li><b>top_speed</b>：这一挡跑到多少 km/h 换挡；</li>
 *   <li><b>shift_rpm</b>：到 top_speed 时的转速 —— <b>最佳换挡转速</b>。
 *       实际转速可以超过它（惯性、手动挂低挡），超过太久会磨损发动机；</li>
 *   <li><b>torque</b>：这一挡的扭矩系数（驱动强度），默认 1.0；</li>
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

    /** 该车生效的挡位表（长度 = 挡数）。 */
    public static Entry[] of(VehicleEntity vehicle) {
        ResourceLocation id = EntityType.getKey(vehicle.getType());
        Entry[] custom = VehicleAudioSpecLoader.gearTable(id);
        if (custom != null && custom.length > 0) {
            return custom;
        }
        return fallback(vehicle);
    }

    /** 兜底：按 forward_gears 等分顶速，红线统一。 */
    public static Entry[] fallback(VehicleEntity vehicle) {
        VehicleAudioSpec spec = VehiclePowertrain.specFor(vehicle);
        int gears = Math.max(1, spec.forwardGears());
        double top = Math.max(1.0, VehiclePowertrain.topKmh(vehicle));
        double span = top / gears;

        Entry[] table = new Entry[gears];
        for (int i = 0; i < gears; i++) {
            table[i] = new Entry((float) (span * (i + 1)), spec.maxRpm(), 1.0f, 1.0f);
        }
        return table;
    }

    /** 当前挡位的定义（越界自动夹取）。 */
    public static Entry at(Entry[] table, int gear) {
        int index = Math.max(0, Math.min(table.length - 1, gear));
        return table[index];
    }

    /** 整体红线（硬上限）：JSON 的 {@code EngineAudio.max_rpm}，缺省用 spec。 */
    public static float hardMaxRpm(VehicleEntity vehicle) {
        VehicleAudioSpec spec = VehiclePowertrain.specFor(vehicle);
        ResourceLocation id = EntityType.getKey(vehicle.getType());
        Float custom = VehicleAudioSpecLoader.hardMaxRpm(id);
        return custom != null && custom > 100f ? custom : spec.maxRpm();
    }
}
