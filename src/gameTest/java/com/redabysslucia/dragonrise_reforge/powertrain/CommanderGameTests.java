package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder("dragonrise_reforge")
@PrefixGameTestTemplate(false)
public final class CommanderGameTests {
    @GameTest(batch = "dr_commander", template = "dr_sbw_floor", timeoutTicks = 2000)
    public static void commanderStations(GameTestHelper test) {
        var sequence = test.startSequence();
        for (var type : List.of(ModEntities.PUMA.get(), ModEntities.K1A1.get(), ModEntities.LEOPARD2A4.get(),
                ModEntities.VT4B.get(), ModEntities.ZTZ99A.get())) {
            var run = new Object() { VehicleEntity vehicle; int gunSeat; int rounds; boolean belt; };
            sequence.thenExecuteAfter(4, () -> run.vehicle = test.spawn(type, 11, 2, 11))
                    .thenWaitUntil(() -> {
                        // Tracked terrain is prepared by a worker while the GameTest clock runs uncapped.
                        if (!VehiclePhysicsApi.hasBody(run.vehicle))
                            test.fail("Waiting for chassis " + type + " at " + run.vehicle.position());
                    }).thenExecuteAfter(18, () -> {
                        var v = run.vehicle;
                        if (!VehiclePhysicsApi.hasBody(v) || v.getOBBs().isEmpty()) test.fail("No chassis " + type);
                        boolean linked = type == ModEntities.VT4B.get() || type == ModEntities.ZTZ99A.get();
                        run.gunSeat = linked ? 1 : type == ModEntities.K1A1.get() ? 3 : 0;
                        int count = type == ModEntities.PUMA.get() ? 9 : Math.max(2, run.gunSeat + 1);
                        for (int i = 0; i < count; i++) {
                            var rider = test.spawn(EntityType.HUSK, 11, 4, 11);
                            rider.setNoAi(true);
                            rider.setBaby(false);
                            if (!v.boardSeat(rider, i) || v.getSeatIndex(rider) != i)
                                test.fail("Cannot board " + type + " seat " + i);
                        }
                        var controlled = v.controlledTurretIds(1);
                        if (v.hasWeapon(1) != linked || controlled.contains("main") ||
                                controlled.size() != (type == ModEntities.ZTZ99A.get() ? 3 : linked ? 2 : 1))
                            test.fail("Bad observer assignment " + type + controlled);
                        var camera = v.getSeat(1).getCameraPos();
                        var start = v.getBonePosition(camera.getPosition(), 1f);
                        float mainYaw = v.getTurretYaw(0), mainPitch = v.getTurretPitch(0);
                        for (var turret : v.controlledTurrets(1)) turret.setYaw(turret.getInitialYaw() + 60f);
                        var end = v.getBonePosition(camera.getZoomPosition(), 1f);
                        if (start == null || end == null || start.distanceTo(end) < .025 ||
                                v.getTurretYaw(0) != mainYaw || v.getTurretPitch(0) != mainPitch)
                            test.fail("Incorrect camera coupling " + type + " " + start + " to " + end);
                        var operator = (Husk) v.getNthEntity(run.gunSeat);
                        if (run.gunSeat != 0 && v.getTurretIndexForGun(operator) != 1)
                            test.fail("Weapon left its mount " + type);
                        if (linked) {
                            // The seat stays in the hull. Aim is read from the camera direction bone.
                            var aim = v.getBoneDirection(camera.getDirection(), 1f);
                            var shot = v.getShootVec(operator, 1f);
                            if (aim == null || shot.dot(aim) < .99)
                                test.fail("Sight and gun directions diverge " + type + " " + shot + " / " + aim);
                        }
                        run.belt = v.getGunData(run.gunSeat).useBackpackAmmo();
                        run.rounds = run.gunSeat == 0 && type == ModEntities.LEOPARD2A4.get() ? 1 : 10;
                        v.modifyGunData(run.gunSeat, data -> {
                            if (run.belt) data.virtualAmmo.set(10);
                            else data.ammo.set(run.rounds);
                        });
                    }).thenExecuteAfter(2, () -> {
                        var v = run.vehicle;
                        var operator = (Husk) v.getNthEntity(run.gunSeat);
                        if (!v.canShoot(operator)) test.fail("Cannot supply ammunition to " + type);
                        v.vehicleShoot(operator, (UUID) null, null);
                    }).thenExecuteAfter(4, () -> {
                        var v = run.vehicle;
                        var gun = v.getGunData(run.gunSeat);
                        int ammo = run.belt ? gun.virtualAmmo.get() : gun.ammo.get();
                        int expected = run.rounds - 1;
                        if (ammo != expected) test.fail("Unexpected ammunition " + type + " remaining=" + ammo);
                        System.out.println("Commander check " + type + " " + v.controlledTurretIds(1));
                        for (var passenger : v.getPassengers()) passenger.discard();
                        v.discard();
                    });
        }
        sequence.thenSucceed();
    }
}
