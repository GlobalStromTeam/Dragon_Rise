package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.model.VehicleBoneRuntime;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;

import java.util.List;
import java.util.UUID;

@GameTestHolder("dragonrise_reforge")
@PrefixGameTestTemplate(false)
public final class CommanderGameTests {
    // Remove movement of the chassis while the native joints turn.
    private static Vector3d localCamera(VehicleEntity vehicle, String bone) {
        var position = vehicle.getBonePosition(bone, 1f);
        if (position == null) throw new IllegalStateException("Missing camera bone " + bone);
        return VehicleBoneRuntime.modelToWorld(vehicle, 1f).invert()
                .transformPosition(new Vector3d(position.x, position.y, position.z));
    }

    @GameTest(batch = "dr_commander", template = "dr_sbw_floor", timeoutTicks = 2000)
    public static void commanderStations(GameTestHelper test) {
        var sequence = test.startSequence();
        for (var type : List.of(ModEntities.PUMA.get(), ModEntities.K1A1.get(), ModEntities.LEOPARD2A4.get(),
                ModEntities.VT4B.get(), ModEntities.ZTZ99A.get())) {
            boolean linked = type == ModEntities.VT4B.get() || type == ModEntities.ZTZ99A.get();
            var run = new Object() {
                VehicleEntity vehicle;
                int gunSeat, rounds;
                boolean belt;
                Vector3d start;
                float mainYaw, mainPitch;
            };
            sequence.thenExecuteAfter(4, () -> run.vehicle = test.spawn(type, 11, 2, 11))
                    .thenWaitUntil(() -> {
                        // Tracked terrain is prepared by a worker while the GameTest clock runs uncapped.
                        if (!VehiclePhysicsApi.hasBody(run.vehicle))
                            test.fail("Waiting for chassis " + type + " at " + run.vehicle.position());
                    }).thenExecuteAfter(18, () -> {
                        var v = run.vehicle;
                        if (!VehiclePhysicsApi.hasBody(v) || v.getOBBs().isEmpty()) test.fail("No chassis " + type);
                        run.gunSeat = linked ? 1 : type == ModEntities.K1A1.get() ? 3 : 0;
                        int count = type == ModEntities.PUMA.get() ? 9 : Math.max(2, run.gunSeat + 1);
                        for (int i = 0; i < count; i++) {
                            // SBW clears direct aim each tick unless a player occupies the controlling seat.
                            LivingEntity rider;
                            if (i == 1) rider = test.makeMockPlayer();
                            else {
                                var husk = test.spawn(EntityType.HUSK, 11, 4, 11);
                                husk.setNoAi(true);
                                husk.setBaby(false);
                                rider = husk;
                            }
                            if (!v.boardSeat(rider, i) || v.getSeatIndex(rider) != i)
                                test.fail("Cannot board " + type + " seat " + i);
                        }
                        var controlled = v.controlledTurretIds(1);
                        if (v.hasWeapon(1) != linked || controlled.contains("main") ||
                                controlled.size() != (type == ModEntities.ZTZ99A.get() ? 3 : linked ? 2 : 1))
                            test.fail("Bad observer assignment " + type + controlled);
                        run.start = localCamera(v, v.getSeat(1).getCameraPos().getPosition());
                        run.mainYaw = v.getTurretYaw(0, 1f);
                        run.mainPitch = v.getTurretPitch(0, 1f);
                        for (var turret : v.controlledTurrets(1)) {
                            v.applyDirectTurretRequest(turret.getDef().getId(), true, turret.getInitialYaw() + 60f,
                                    turret.getInitialPitch(), Float.NaN, Float.NaN, Float.NaN);
                        }
                    }).thenWaitUntil(() -> {
                        var v = run.vehicle;
                        for (var turret : v.controlledTurrets(1)) {
                            String id = turret.getDef().getId();
                            var pose = VehiclePhysics.INSTANCE.solvedArticulationState(v, id, 1f);
                            if (pose == null) test.fail("Missing native mount " + type + " " + id);
                            double yaw = Math.toDegrees(pose.getTurretYawRad());
                            if (Math.abs(Mth.wrapDegrees(yaw - turret.getInitialYaw() - 60)) > 2)
                                test.fail("Waiting for commander servo " + type + " " + id + " yaw=" + yaw);
                        }
                    }).thenExecute(() -> {
                        var v = run.vehicle;
                        var camera = v.getSeat(1).getCameraPos();
                        var end = localCamera(v, camera.getZoomPosition());
                        // Allow small joint corrections during suspension settling.
                        if (run.start.distance(end) < .025 ||
                                Math.abs(Mth.wrapDegrees(v.getTurretYaw(0, 1f) - run.mainYaw)) > 2 ||
                                Math.abs(v.getTurretPitch(0, 1f) - run.mainPitch) > 2)
                            test.fail("Incorrect camera coupling " + type + " " + run.start + " to " + end
                                    + " main=" + v.getTurretYaw(0, 1f) + "/" + v.getTurretPitch(0, 1f));
                        var operator = (LivingEntity) v.getNthEntity(run.gunSeat);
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
                        var operator = (LivingEntity) v.getNthEntity(run.gunSeat);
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
