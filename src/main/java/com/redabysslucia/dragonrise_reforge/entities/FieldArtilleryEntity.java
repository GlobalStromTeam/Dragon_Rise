package com.redabysslucia.dragonrise_reforge.entities;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** Emplaced guns use the first seat for elevation and SBW's regular Cannon firing cycle. */
public final class FieldArtilleryEntity extends WheelAimedArtillery {
    public FieldArtilleryEntity(EntityType<?> type, Level level) {
        super(type, level, 0);
    }
}
