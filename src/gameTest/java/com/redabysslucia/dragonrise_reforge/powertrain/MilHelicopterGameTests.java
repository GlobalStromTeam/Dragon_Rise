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

import java.util.HashSet;
import java.util.UUID;

@GameTestHolder("dragonrise_reforge")
@PrefixGameTestTemplate(false)
public final class MilHelicopterGameTests {
    private static Husk[] board(GameTestHelper test, VehicleEntity heli, int count) {
        if (heli.computed().getEngineType() != EngineType.HELICOPTER || !VehiclePhysicsApi.hasBody(heli)
                || heli.getOBBs().isEmpty() || heli.getMaxPassengers() != count)
            test.fail("Missing helicopter, collision or passenger data on " + heli);
        var riders = new Husk[count];
        var eyes = new HashSet<Vec3>();
        for (int index = 0; index < count; index++) {
            var rider = test.spawn(EntityType.HUSK, 11, 4, 11);
            rider.setNoAi(true);
            rider.setBaby(false);
            riders[index] = rider;
            if (!heli.boardSeat(rider, index) || heli.getSeatIndex(rider) != index)
                test.fail("Boarding failed at " + index);
            var seat = heli.getSeat(index);
            var camera = seat.getCameraPos();
            var eye = heli.getBonePosition(camera.getPosition(), 1f);
            if (eye == null || !eyes.add(eye) || !heli.seatHasThirdPersonBone(index)
                    || heli.getBonePosition(seat.getDismountInfo().getPosition(), 1f) == null)
                test.fail("Camera or dismount missing at " + index);
            boolean gunner = count == 14 && (index == 2 || index == 3);
            if (heli.hasWeapon(index) != gunner) test.fail("Incorrect gun assignment at " + index);
        }
        return riders;
    }

    private static void remove(VehicleEntity heli) {
        for (var rider : heli.getPassengers()) rider.discard();
        heli.discard();
    }

    @GameTest(batch = "mil_flight", template = "dr_sbw_floor", timeoutTicks = 900)
    public static void milTakeoff(GameTestHelper test) {
        var sequence = test.startSequence();
        for (var type : java.util.List.of(ModEntities.MI4.get(), ModEntities.MI8.get())) {
            var run = new Object() { VehicleEntity heli; double start; };
            sequence.thenExecuteAfter(5, () -> run.heli = test.spawn(type, 11, 2, 11))
                    .thenExecuteAfter(35, () -> {
                        var pilot = test.spawn(EntityType.ARMOR_STAND, 11, 4, 11);
                        if (!run.heli.boardSeat(pilot, 0) || run.heli.getActiveDriver() != pilot)
                            test.fail("No active pilot on " + type);
                        run.heli.setEnergy(run.heli.getMaxEnergy());
                        run.start = run.heli.getY();
                    }).thenWaitUntil(() -> {
                        var heli = run.heli;
                        heli.processInput((short) 4);
                        double rise = heli.getY() - run.start;
                        if (heli.isWreck() || !(rise > 2) || heli.getEnergy() >= heli.getMaxEnergy())
                            test.fail("Waiting for takeoff " + type + " rise=" + rise + " power=" + heli.getPower());
                        System.out.println("Mil takeoff " + type + " rise=" + rise);
                        remove(heli);
                    });
        }
        sequence.thenSucceed();
    }

    @GameTest(batch = "mil", template = "dr_sbw_floor", timeoutTicks = 180)
    public static void mi4Transport(GameTestHelper test) {
        var heli = test.spawn(ModEntities.MI4.get(), 11, 2, 11);
        test.startSequence().thenExecuteAfter(24, () -> {
            board(test, heli, 10);
            remove(heli);
        }).thenSucceed();
    }

    @GameTest(batch = "mil", template = "dr_sbw_floor", timeoutTicks = 180)
    public static void mi8DoorGuns(GameTestHelper test) {
        var heli = test.spawn(ModEntities.MI8.get(), 11, 2, 11);
        var crew = new Husk[2];
        test.startSequence().thenExecuteAfter(24, () -> {
            var riders = board(test, heli, 14);
            for (int i = 0; i < 2; i++) {
                String side = i == 0 ? "left" : "right";
                int seat = i + 2;
                crew[i] = riders[seat];
                if (!("PKM_" + side).equals(heli.getGunName(seat)) || heli.getTurretIndexForGun(crew[i]) != i)
                    test.fail("Wrong station for " + side);
                Vec3 joint = heli.getBonePosition("turret_" + side + "_pitch", 1f);
                Vec3 muzzle = heli.getShootPos(seat, 1f);
                Vec3 ray = heli.getShootVec(seat, 1f);
                Vec3 seatPos = heli.getBonePosition(heli.getSeat(seat).getPosition(), 1f);
                Vec3 outward = joint.subtract(seatPos).multiply(1, 0, 1).normalize();
                if (heli.getTransformDirection(1f, crew[i]).dot(outward) < .94 || ray.dot(outward) < .94 || muzzle.subtract(joint).dot(ray) < .78)
                    test.fail("Muzzle mismatch " + side + " " + joint + " -> " + muzzle + " ray " + ray + " seat " + heli.getTransformDirection(1f, crew[i]));
                heli.modifyGunData(seat, data -> data.ammo.set(10));
            }
            heli.vehicleShoot(crew[0], (UUID) null, null);
        }).thenExecuteAfter(3, () -> {
            checkAmmo(test, heli, 9, 10);
            heli.vehicleShoot(crew[1], (UUID) null, null);
        }).thenExecuteAfter(3, () -> {
            checkAmmo(test, heli, 9, 9);
            for (int i = 0; i < 2; i++) {
                var gun = heli.getTurret(i);
                gun.setYaw(gun.getInitialYaw() + 91);
                gun.clampAngles();
                if (Math.abs(gun.getYaw() - gun.getInitialYaw() - 56) > .01)
                    test.fail("Door gun yaw limit " + i);
            }
            remove(heli);
        }).thenSucceed();
    }

    private static void checkAmmo(GameTestHelper test, VehicleEntity heli, int left, int right) {
        int l = heli.getGunData(2).ammo.get(), r = heli.getGunData(3).ammo.get();
        if (l != left || r != right) test.fail("Unexpected PKM ammunition " + l + " / " + r);
    }
}
