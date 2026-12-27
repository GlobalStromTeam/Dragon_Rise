package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.init.ModSounds;
import com.mojang.authlib.GameProfile;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.projectile.V750Entity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class S75DvinaGameTests {
    private static final class Pilot extends FakePlayer {
        int locking;
        int locked;

        Pilot(GameTestHelper test) {
            super(test.getLevel(), new GameProfile(UUID.randomUUID(), "S75TestPilot"));
        }

        @Override
        public void playNotifySound(SoundEvent sound, SoundSource source, float volume, float pitch) {
            if (sound == ModSounds.LOCKING_WARNING.get()) locking++;
            if (sound == ModSounds.LOCKED_WARNING.get()) locked++;
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "s75_crew", timeoutTicks = 225)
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
        var pilot = new Pilot(test);
        if (!aircraft.boardSeat(pilot, 0)) test.fail("Missing F-14 pilot");

        // Acquire a fresh contact without a missile or any reserve ammunition.
        var reserve = site.getItem(0).copy();
        site.setItem(0, ItemStack.EMPTY);
        site.modifyGunData("AAMissile", data -> data.ammo.set(0));
        test.runAfterDelay(60, () -> {
            if (pilot.locking == 0 || pilot.locked < 5 || site.getAmmoCount("AAMissile") != 0)
                test.fail("No sustained empty-rail warning: " + pilot.locking + "/" + pilot.locked);
            site.modifyGunData("AAMissile", data -> data.ammo.set(1));
            site.setItem(0, reserve);
        });
        test.runAfterDelay(220, () -> test.fail("No launch, crew=" + site.getNthEntity(0)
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
                missile.discard(); // Only the launcher can produce warnings during the reload.
                int locked = pilot.locked;
                int locking = pilot.locking;
                test.runAfterDelay(16, () -> {
                    if (pilot.locked < locked + 7 || pilot.locking != locking || !site.getGunData("AAMissile").reloading())
                        test.fail("Lock interrupted by launch or reload");
                    gunner.addTag("dr_passive");
                    int last = pilot.locked;
                    test.runAfterDelay(10, () -> {
                        if (pilot.locked != last || pilot.locking != locking) test.fail("Warning after deactivation");
                        pilot.stopRiding();
                        gunner.discard();
                        site.discard();
                        aircraft.discard();
                        test.succeed();
                    });
                });
                return;
            }
        });
    }
}
