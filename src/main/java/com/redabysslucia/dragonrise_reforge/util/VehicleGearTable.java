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
 *     "gears": [
 *       { "top_speed": 12.6, "max_rpm": 6300 },
 *       { "top_speed": 25.2, "max_rpm": 6600 },
 *       { "top_speed": 37.8, "max_rpm": 6900 },
 *       { "top_speed": 50.4, "max_rpm": 7000 },
 *       { "top_speed": 63.0, "max_rpm": 7000 }
 *     ]
 *   }
 * </pre>
 * 数组长度就是挡数；每挡自己决定换挡车速与红线转速，不再依赖齿比推算。
 *
 * <p>没写的载具走兜底：按 {@code forward_gears} 等分顶速，红线统一用 {@code max_rpm}。
 */
public final class VehicleGearTable {

    /** 一挡的定义 */
    public record Entry(float topSpeed, float maxRpm) {
        /** 这一挡每 1 km/h 对应多少转（等价于该挡的齿比）。 */
        public float rpmPerKmh() {
            return maxRpm / Math.max(0.5f, topSpeed);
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
            table[i] = new Entry((float) (span * (i + 1)), spec.maxRpm());
        }
        return table;
    }

    /** 当前挡位的定义（越界自动夹取）。 */
    public static Entry at(Entry[] table, int gear) {
        int index = Math.max(0, Math.min(table.length - 1, gear));
        return table[index];
    }
}
