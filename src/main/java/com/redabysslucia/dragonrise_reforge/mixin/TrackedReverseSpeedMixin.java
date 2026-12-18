package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import net.minecraftforge.registries.ForgeRegistries;
import kotlin.Unit;
import kotlin.jvm.functions.Function0;
import kotlinx.serialization.json.JsonPrimitive;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = VehiclePhysics.class, remap = false)
public abstract class TrackedReverseSpeedMixin {
    @Unique
    private static final String DR_KEYS = "Lcom/atsuishio/superbwarfare/physics/VehiclePhysics;keyThrottle(ZZ)F";

    @Shadow
    private float keyThrottle(boolean forward, boolean backward) { throw new AssertionError(); }

    // Input refresh and the tick command can overwrite one another. Both start from raw keys.
    @Redirect(method = "refreshDriveInput", at = @At(value = "INVOKE", target = DR_KEYS), require = 1)
    private float dr$refreshReverse(VehiclePhysics owner, boolean forward, boolean backward, VehicleEntity vehicle, EngineType engine) {
        return dr$scaleReverse(keyThrottle(forward, backward), vehicle);
    }

    @Redirect(method = "control", at = @At(value = "INVOKE", target = DR_KEYS, ordinal = 1), require = 1)
    private float dr$tickReverse(VehiclePhysics owner, boolean forward, boolean backward, VehicleEntity vehicle, Function0<Unit> action) {
        return dr$scaleReverse(keyThrottle(forward, backward), vehicle);
    }

    @Unique
    private static float dr$scaleReverse(float throttle, VehicleEntity vehicle) {
        if (throttle >= 0) return throttle;
        var id = ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType());
        if (id == null || !"dragonrise_reforge".equals(id.getNamespace())) return throttle;
        var data = vehicle.computed();
        // SBW already applies the transmission's directional speed cap to the track targets.
        var transmission = data.getPhysics().getTransmission();
        if (transmission != null && transmission.getMaxReverseSpeedMps() != null) return throttle;
        var tracked = data.getPhysics().getTracked();
        if (tracked == null || !(data.getEngineInfo().get("MaxBackwardSpeedRate") instanceof JsonPrimitive rate)) return throttle;
        double max = tracked.getDrivetrain().getMaxSpeed();
        if (!(max > 0)) return throttle;
        try {
            double ratio = Math.abs(Double.parseDouble(rate.getContent())) * 20.0 / max;
            if (Double.isFinite(ratio) && ratio < 1) return (float) (throttle * ratio);
        } catch (NumberFormatException ignored) {
            // A malformed optional rate leaves the original command intact.
        }
        return throttle;
    }
}
