package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.data.gun.GunData;
import com.atsuishio.superbwarfare.data.mob_guns.MobGunData;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.powertrain.AdvancedDriving;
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

    static boolean onFoot(LivingEntity target) {
        return target instanceof Player && !target.isPassenger() && !target.isFallFlying();
    }

    @Nullable
    static Entity targetFor(TerroristEntity gunner, @Nullable LivingEntity candidate) {
        if (candidate == null || !candidate.isAlive() || candidate.isSpectator()) return null;
        if (candidate instanceof Player player && player.isCreative()) return null;
        if (!(candidate instanceof Player || candidate instanceof ArmedNpc)) return null;
        boolean air = gunner.role == TerroristEntity.Role.ANTI_AIR;
        Entity target = candidate.getRootVehicle();
        if (!(target instanceof VehicleEntity vehicle) || !vehicle.isAlive() || vehicle.isWreck()) return null;
        if (air ? !vehicle.isAerialVehicle() || vehicle.onGround() || vehicle.isInWater()
                : vehicle.isAerialVehicle() || !AdvancedDriving.ground(vehicle)) return null;
        double distance = gunner.distanceToSqr(target);
        if (distance < 12 * 12 || distance > CombatSenses.SIGHT * CombatSenses.SIGHT) return null;
        return target;
    }

    @Override Entity weaponTarget(LivingEntity target) {
        if (gunner.weapons.rifle()) return onFoot(target) ? target : null;
        return gunner.weapons.holdingLauncher() ? targetFor(gunner, target) : null;
    }

    @Override double blastRadius() { return gunner.weapons.rifle() ? 0 : 4; }

    @Override
    boolean fire(GunData gun, MobGunData loadout, Entity target, Vec3 from, Vec3 point) {
        // Igla needs the real vehicle UUID and the gunner's look direction for its launch phase.
        if (!gunner.weapons.rifle() && gunner.role == TerroristEntity.Role.ANTI_AIR) {
            gunner.lookAt(target, 30, 30);
            gun.shoot(gunner, spread(loadout), loadout.getZoom(), target.getUUID());
            return true;
        }
        return super.fire(gun, loadout, target, from, point);
    }
}
