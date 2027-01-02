package com.redabysslucia.dragonrise_reforge.client.renderer.entity;

import com.atsuishio.superbwarfare.client.model.entity.VehicleModelInstance;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.entities.MultiStationVehicle;
import net.minecraft.util.Mth;

/** Use the same local axes for rendering, muzzle positions and aiming cameras. */
final class StationPose {
    private StationPose() {}

    static void apply(VehicleEntity entity, VehicleModelInstance model, float tick) {
        if (!(entity instanceof MultiStationVehicle vehicle)) return;
        var main = model.getBone("turret");
        var yaw = model.getBone("passengerWeaponStationYaw");
        var pitch = model.getBone("passengerWeaponStationPitch");
        if (main != null) main.rotation.rotationY(vehicle.mainYaw(tick) * Mth.DEG_TO_RAD);
        if (yaw != null) yaw.rotation.rotationY(vehicle.stationYaw(tick) * Mth.DEG_TO_RAD);
        if (pitch != null) pitch.rotation.rotationX(-vehicle.stationPitch(tick) * Mth.DEG_TO_RAD);
    }
}
