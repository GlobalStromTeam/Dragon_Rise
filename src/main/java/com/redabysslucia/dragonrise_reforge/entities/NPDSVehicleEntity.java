package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.players.OldUsersConverter;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

import java.util.UUID;

/** 0.8.10 由 VehicleEntity 按数据中的 Automation 驱动防空炮。 */
public abstract class NPDSVehicleEntity extends VehicleEntity {
    protected NPDSVehicleEntity(EntityType<?> type, Level level) {
        super(type, level);
        noCulling = true;
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        // 旧 AutoAimableEntity 在根级写入开关和所有者。已升级的存档始终以新字段为准。
        if (!level().isClientSide && !tag.contains("Automation", Tag.TAG_COMPOUND)
                && (tag.contains("Active", Tag.TAG_BYTE) || tag.contains("Owner"))) {
            CompoundTag automation = new CompoundTag();
            automation.putBoolean("Active", tag.getBoolean("Active"));
            if (tag.hasUUID("Owner")) {
                automation.putUUID("Owner", tag.getUUID("Owner"));
            } else if (tag.contains("Owner", Tag.TAG_STRING) && getServer() != null) {
                UUID owner = OldUsersConverter.convertMobOwnerIfNecessary(getServer(), tag.getString("Owner"));
                if (owner != null) automation.putUUID("Owner", owner);
            }
            if (tag.contains("TargetingConfig", Tag.TAG_COMPOUND)) {
                automation.put("TargetingConfig", tag.getCompound("TargetingConfig").copy());
            }
            tag = tag.copy();
            tag.put("Automation", automation);
        }
        super.readAdditionalSaveData(tag);
    }
}
