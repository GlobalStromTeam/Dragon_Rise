package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder("dragonrise_reforge")
@PrefixGameTestTemplate(false)
public final class FixedWeaponGameTests {
    @GameTest(batch = "dr_fixed", template = "dr_sbw_floor", timeoutTicks = 2600)
    public static void fixedWeaponBurst(GameTestHelper test) {
        var sequence = test.startSequence();
        // Spark builds its first terrain mesh asynchronously. Request it before placing the test stands.
        var probe = test.spawn(ModEntities.DSHK.get(), 11, 4, 11);
        sequence.thenExecuteAfter(120, probe::discard);
        double floor = test.absolutePos(new net.minecraft.core.BlockPos(11, 1, 11)).getY();
        for (var type : List.of(ModEntities.DSHK.get(), ModEntities.M2.get(), ModEntities.qjz89.get(),
                ModEntities.MK19.get(), ModEntities.ZU23.get(), ModEntities.SPG9.get(),
                ModEntities.HJ8.get(), ModEntities.R9M133.get(), ModEntities.MILAN_F1.get())) {
            int rounds = type == ModEntities.SPG9.get() || type == ModEntities.HJ8.get()
                    || type == ModEntities.R9M133.get() || type == ModEntities.MILAN_F1.get() ? 1 : 10;
            var run = new Object() { VehicleEntity mount; Husk shooter; Vec3 start; double drift; };
            // Spawn above the floor. Allow the stand to land before measuring the effect of firing.
            sequence.thenExecuteAfter(4, () -> run.mount = test.spawn(type, 11, 3, 11))
                    .thenExecuteAfter(65, () -> {
                        var mount = run.mount;
                        if (Math.abs(mount.getY() - floor) > 1.5) test.fail("Mount missed floor before firing " + type
                                + " floor=" + floor + " start=" + mount.position());
                        if (!VehiclePhysicsApi.hasBody(mount) || mount.computed().getEngineType() != EngineType.FIXED)
                            test.fail("Missing physical mount " + type);
                        run.shooter = test.spawn(EntityType.HUSK, 11, 4, 11);
                        run.shooter.setNoAi(true);
                        run.shooter.setBaby(false);
                        if (!mount.boardSeat(run.shooter, 0)) test.fail("Failed to board " + type);
                        mount.modifyGunData(0, data -> data.ammo.set(rounds));
                    }).thenExecuteAfter(5, () -> run.start = run.mount.position());
            for (int i = 0; i < 55; i++) {
                int tick = i;
                sequence.thenExecuteAfter(1, () -> {
                    if (tick == 0 || (rounds > 1 && tick < 20 && tick % 3 == 0))
                        run.mount.vehicleShoot(run.shooter, (UUID) null, null);
                    run.drift = Math.max(run.drift, run.start.distanceTo(run.mount.position()));
                });
            }
            sequence.thenExecute(() -> {
                int shots = rounds - run.mount.getGunData(0).ammo.get();
                System.out.println("Fixed burst " + type + " shots=" + shots + " drift=" + run.drift
                        + " from " + run.start + " to " + run.mount.position());
                if (shots < 1 || !(run.drift < 0.1) || run.mount.isRemoved())
                    test.fail("Unstable mount " + type + " shots=" + shots + " drift=" + run.drift);
                run.shooter.discard();
                run.mount.discard();
            });
        }
        sequence.thenSucceed();
    }
}
