package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.entities.utils.DragonriseVehicleBase;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** 双座固定翼，起落架由 DragonriseVehicleBase 的 gear_up / gear_down 状态机驱动。 */
public class Emb314Entity extends DragonriseVehicleBase {
    public Emb314Entity(EntityType<Emb314Entity> type, Level level) {
        super(type, level);
    }
}
