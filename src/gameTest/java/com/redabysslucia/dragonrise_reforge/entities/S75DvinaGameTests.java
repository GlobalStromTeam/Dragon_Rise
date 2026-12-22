package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.projectile.V750Entity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class S75DvinaGameTests {
    @GameTest(template = "dr_sbw_floor", batch = "s75_crew", timeoutTicks = 145)
    public static void crewedLauncher(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(11, 3, 4));
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPosition(pos.getCenter());
        level.getServer().getCommands().performPrefixedCommand(source, "function dragonrise_reforge:spawn/s75_dvina");
        var sites = level.getEntitiesOfClass(S75DvinaEntity.class, new AABB(pos).inflate(3));
        if (sites.size() != 1) test.fail("Expected one S-75 from the spawn function");
        var site = sites.get(0);
        var gunner = site.getNthEntity(0);
        if (gunner == null || gunner.getType() != ModEntities.TERRORIST_ANTI_AIR.get()
                || site.getAutomation().getOwnerUUID() != null) test.fail("Missing independent S-75 crew");
        if (site.getAmmoCount("AAMissile") != 1 || !site.getGunData("AAMissile").hasBackupAmmo(site))
            test.fail("Missing S-75 ammunition");

        // The test structure can be underground. Keep the target above the actual world surface.
        var column = test.absolutePos(new BlockPos(11, 0, 20));
        int sky = level.getHeight(Heightmap.Types.WORLD_SURFACE, column.getX(), column.getZ()) + 40;
        var aircraft = test.spawn(ModEntities.F14.get(), 11, sky - column.getY(), 20);
        Vec3 hover = aircraft.position();
        test.runAfterDelay(140, () -> test.fail("No launch, crew=" + site.getNthEntity(0)
                + ", ammo=" + site.getAmmoCount("AAMissile") + ", stock=" + site.getItem(0)
                + ", up=" + site.getTurretPitch(0) + ", yaw=" + site.getTurretYaw(0)
                + ", base=" + site.position() + ", plane=" + aircraft.position()
                + ", clearance=" + S75DvinaEntity.heightAboveSurface(level, aircraft)
                + ", wreck=" + aircraft.isWreck() + ", airborne=" + !aircraft.onGround()));
        test.onEachTick(() -> {
            aircraft.moveTo(hover.x, hover.y, hover.z);
            aircraft.setDeltaMovement(Vec3.ZERO);
            aircraft.setOnGround(false);
            for (var missile : level.getEntitiesOfClass(V750Entity.class, site.getBoundingBox().inflate(80))) {
                if (missile.getOwner() != gunner) continue;
                if (!aircraft.getStringUUID().equals(missile.getTargetUUID()) || site.getAmmoCount("AAMissile") != 0)
                    test.fail("Expected a crew-fired V-750 locked to the aircraft");
                missile.discard();
                gunner.discard();
                site.discard();
                aircraft.discard();
                test.succeed();
                return;
            }
        });
    }
}
