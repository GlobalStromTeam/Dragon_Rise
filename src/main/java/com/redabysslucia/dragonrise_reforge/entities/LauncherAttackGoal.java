package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;


/** SBW guidance needs the vehicle UUID rather than the passenger UUID. */
final class LauncherAttackGoal extends InfantryCombatGoal {
    private final TerroristEntity gunner;

    LauncherAttackGoal(TerroristEntity gunner) {
        super(gunner);
        this.gunner = gunner;
    }

    @Nullable
    static Entity targetFor(TerroristEntity gunner, @Nullable LivingEntity candidate) {
        if (candidate == null || !candidate.isAlive() || candidate.isSpectator()) return null;
        if (candidate instanceof Player player && player.isCreative()) return null;
        if (!(candidate instanceof Player || candidate instanceof PeacekeeperEntity)) return null;
        boolean air = gunner.role == TerroristEntity.Role.ANTI_AIR;
        Entity target = candidate.getRootVehicle();
        if (target instanceof VehicleEntity vehicle) {
            if (!vehicle.isAlive() || vehicle.isWreck() || vehicle.isAerialVehicle() != air) return null;
            if (air && (vehicle.onGround() || vehicle.isInWater())) return null;
        } else if (!air || target != candidate || !candidate.isFallFlying()) {
            return null;
        }
        double distance = gunner.distanceToSqr(target);
        if (distance < 12 * 12 || distance > CombatSenses.SIGHT * CombatSenses.SIGHT) return null;
        return target;
    }

    @Override Entity weaponTarget(LivingEntity target) { return targetFor(gunner, target); }
    @Override double blastRadius() { return 4; }

    @Override
    boolean fire(GunData gun, MobGunData loadout, Entity target, Vec3 from, Vec3 point) {
        // Igla needs the real vehicle UUID and the gunner's look direction for its launch phase.
        if (gunner.role == TerroristEntity.Role.ANTI_AIR) {
            gunner.lookAt(target, 30, 30);
            gun.shoot(gunner, loadout.getSpread(), loadout.getZoom(), target.getUUID());
            return true;
        }
        return super.fire(gun, loadout, target, from, point);
    }
}
