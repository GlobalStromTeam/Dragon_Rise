package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.GunProp;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public final class M106Entity extends WheelAimedArtillery {
    private static final int GUNNER = 1;
    private static final String MORTAR = "Main";
    private int nextLoadTick;

    public M106Entity(EntityType<M106Entity> type, Level level) {
        super(type, level, GUNNER);
    }

    @Override
    public void vehicleShoot(LivingEntity living, UUID target, Vec3 pos) {
        if (living != null && getSeatIndex(living) == GUNNER) {
            vehicleShoot(living, MORTAR, target, pos);
        } else {
            super.vehicleShoot(living, target, pos);
        }
    }

    @Override
    public void vehicleShoot(LivingEntity living, String weapon, UUID target, Vec3 pos) {
        if (MORTAR.equals(weapon)) {
            if (!(living instanceof Player player) || !isMortarGunner(player)
                    || tickCount < nextLoadTick || !canShoot(player)) return;
            var gun = getGunData(MORTAR);
            if (gun == null || level().isClientSide) return;
            // As in MortarEntity, one round leaves the tube at tick 20 of a 25-tick cycle.
            // Queue by weapon name so changing seats cannot redirect the pending shot to the MG.
            nextLoadTick = tickCount + 25;
            level().playSound(null, getX(), getY(), getZ(), gun.get(GunProp.SOUND_INFO).vehicleReload,
                    SoundSource.PLAYERS, 1f, 1f);
        }
        super.vehicleShoot(living, weapon, target, pos);
    }
}
