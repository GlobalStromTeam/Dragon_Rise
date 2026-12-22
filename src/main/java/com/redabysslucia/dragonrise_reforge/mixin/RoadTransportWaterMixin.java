package com.redabysslucia.dragonrise_reforge.mixin;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsModel;
import com.atsuishio.superbwarfare.data.vehicle.DefaultVehicleData;
import com.atsuishio.superbwarfare.physics.CollisionPart;
import com.atsuishio.superbwarfare.physics.RigidState;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.atsuishio.superbwarfare.physics.VehiclePhysicsSettings;
import com.atsuishio.superbwarfare.physics.WheelStationSpec;
import com.atsuishio.superbwarfare.physics.tracked.TrackedVehicleSpec;
import com.atsuishio.superbwarfare.physics.water.AmphibiousWaterSpec;
import com.atsuishio.superbwarfare.physics.water.AmphibiousWaterSpecResolver;
import com.redabysslucia.dragonrise_reforge.entities.RoadTransportEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

@Mixin(value = VehiclePhysics.class, remap = false)
public abstract class RoadTransportWaterMixin {
    @Redirect(method = "buildSpec", require = 1, at = @At(value = "INVOKE", target =
            "Lcom/atsuishio/superbwarfare/physics/water/AmphibiousWaterSpecResolver;resolve("
            + "Ljava/lang/String;Lcom/atsuishio/superbwarfare/data/vehicle/DefaultVehicleData;"
            + "Lcom/atsuishio/superbwarfare/physics/VehiclePhysicsSettings;Ljava/util/List;Ljava/util/List;"
            + "Lcom/atsuishio/superbwarfare/physics/tracked/TrackedVehicleSpec;DD)"
            + "Lcom/atsuishio/superbwarfare/physics/water/AmphibiousWaterSpec;"))
    private AmphibiousWaterSpec dragonrise$water(AmphibiousWaterSpecResolver resolver, String id,
            DefaultVehicleData data, VehiclePhysicsSettings settings, List<CollisionPart> parts,
            List<WheelStationSpec> wheels, TrackedVehicleSpec tracked, double halfWidth, double height,
            Entity entity, RigidState state, VehiclePhysicsModel model) {
        var spec = resolver.resolve(id, data, settings, parts, wheels, tracked, halfWidth, height);
        return entity instanceof RoadTransportEntity road ? road.limitWaterSpeed(spec) : spec;
    }
}
