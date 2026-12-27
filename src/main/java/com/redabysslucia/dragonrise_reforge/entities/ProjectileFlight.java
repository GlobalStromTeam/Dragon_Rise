package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.projectile.CannonShellEntity;
import com.atsuishio.superbwarfare.entity.projectile.FastThrowableProjectile;
import com.atsuishio.superbwarfare.entity.projectile.MediumRocketEntity;
import com.atsuishio.superbwarfare.entity.projectile.MissileProjectile;
import com.atsuishio.superbwarfare.entity.projectile.MortarShellEntity;
import com.atsuishio.superbwarfare.entity.projectile.SmallCannonShellEntity;
import com.atsuishio.superbwarfare.entity.projectile.SmallRocketEntity;
import com.redabysslucia.dragonrise_reforge.entities.projectile.AAshellEntity;
import net.minecraft.util.Mth;

/** Server-side limits applied to the actual round, after SBW resolves ammo variants and launch speed. */
public final class ProjectileFlight {
    private ProjectileFlight() {}

    public static boolean local(FastThrowableProjectile shot) {
        // Includes addon shells opting into SBW tickets. Small shells/rockets also trace into
        // neighbouring chunks synchronously, even though they never ask SBW for a ticket.
        return !(shot instanceof MissileProjectile) && (shot.forceLoadChunk()
                || shot instanceof SmallCannonShellEntity || shot instanceof SmallRocketEntity);
    }

    public static int maxTicks(FastThrowableProjectile shot) {
        var velocity = shot.getDeltaMovement();
        if (shot instanceof MissileProjectile) {
            // A gun can switch from AP to wire guidance. Keep the resolved missile / guided bomb
            // fuse (including 3600-tick BVR and longer cruise profiles), never the gun's AP limit.
            return shot.getLife();
        }
        if (shot instanceof MortarShellEntity) return 240;
        if (shot instanceof CannonShellEntity && shot.getLife() > 400) return 800; // artillery
        if (shot instanceof MediumRocketEntity) {
            // Leave room for a high-angle Type 63 trajectory. BM-13's shorter fuse wins.
            double gravity = shot.getCustomGravity();
            return gravity > 0 ? Mth.clamp((int)Math.ceil(2 * velocity.y / gravity + 40), 200, 400) : 400;
        }
        boolean light = shot instanceof AAshellEntity || shot instanceof SmallCannonShellEntity;
        // 1024 matches SBW's light-shell self-destruct distance. Derive the direct-fire
        // window once from launch speed so slow HE does not inherit a sabot's short fuse.
        return Mth.clamp((int)Math.ceil((light ? 1024 : 2048) / velocity.length()), 40, light ? 160 : 320);
    }
}
