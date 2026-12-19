package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.physics.air.AirPhysicsSpec;
import com.google.common.collect.MapMaker;

import java.util.Map;

/** 只传递装配时确定的固定翼特性。Spark 解析特性时无需读取实体或世界。 */
public final class FlightDrive {
    private static final Map<AirPhysicsSpec, Boolean> THRUST_ONLY = new MapMaker().weakKeys().makeMap();

    private FlightDrive() {}

    public static void markThrustOnly(AirPhysicsSpec spec) {
        if (spec != null) THRUST_ONLY.put(spec, true);
    }

    public static boolean thrustOnly(AirPhysicsSpec spec) {
        return THRUST_ONLY.containsKey(spec);
    }
}
