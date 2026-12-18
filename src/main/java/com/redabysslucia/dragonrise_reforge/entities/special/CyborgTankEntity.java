package com.redabysslucia.dragonrise_reforge.entities.special;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

@SuppressWarnings("removal")
public class CyborgTankEntity extends VehicleEntity {
    public CyborgTankEntity(EntityType<?> pEntityType, Level pLevel) {
        super(pEntityType, pLevel);
    }

    /** The body-mounted station stabilizes against hull pitch and roll. */
    public float getCompensatedGunPitch(float partialTicks) {
        float a = this.getTurretYaw(1, partialTicks);
        float r = (Mth.abs(a) - 90f) / 90f;
        float r2;

        if (Mth.abs(a) <= 90f) {
            r2 = a / 90f;
        } else {
            if (a < 0) {
                r2 = -(180f + a) / 90f;
            } else {
                r2 = (180f - a) / 90f;
            }
        }

        float x = Mth.lerp(partialTicks, this.getTurretPitchO(1), this.getTurretPitch(1));
        float xV = Mth.lerp(partialTicks, this.xRotO, this.getXRot());
        float z = Mth.lerp(partialTicks, this.getPrevRoll(), this.getRoll());

        return x + r * xV + r2 * z;
    }
}
