package com.redabysslucia.dragonrise_reforge.entities.utils;

import com.atsuishio.superbwarfare.Mod;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.redabysslucia.dragonrise_reforge.utils.AirshipInfo;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

public abstract class AirshipVehicle extends VehicleEntity {
    private static final Gson GSON = new Gson();
    private AirshipInfo engineCache;

    public AirshipVehicle(EntityType<?> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
    }

    /** 仅在 SBW 没有接管刚体时，VehiclePhysics.control 才会调用这里的备用推进逻辑。 */
    @Override
    public void travel() {
        if (engineCache == null) {
            try {
                engineCache = GSON.fromJson(computed().getEngineInfo().toString(), AirshipInfo.class);
            } catch (JsonParseException e) {
                Mod.LOGGER.error("Failed to parse engine info for vehicle {}", this, e);
            }
        } else {
            engineCache.work(this);
        }
    }
}
