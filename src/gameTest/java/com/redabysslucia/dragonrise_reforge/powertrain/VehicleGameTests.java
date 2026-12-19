package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.atsuishio.superbwarfare.physics.ground.GroundTransmission;
import com.atsuishio.superbwarfare.physics.ground.GroundTransmissionInput;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** 真实 Forge 服务端和 Spark 物理车身。挡位请求在驾驶输入解析之后注入。 */
@GameTestHolder("dragonrise_reforge")
@PrefixGameTestTemplate(false)
public final class VehicleGameTests {
    @GameTest(template = "dr_sbw_floor", timeoutTicks = 480)
    public static void armorRunningGear(GameTestHelper test) {
        List<EntityType<? extends VehicleEntity>> types = List.of(
                ModEntities.AMX_10P.get(), ModEntities.MCV_80_WARRIOR.get(), ModEntities.AMX_30B.get(),
                ModEntities.LEOPARD_1.get(), ModEntities.M109G.get(), ModEntities.M48GA2_448_EDGE.get(),
                ModEntities.CHIEFTAIN_MK10.get(), ModEntities.CHALLENGER_1_MK3.get(), ModEntities.NAMER_30.get(),
                ModEntities.MERKAVA_MK1.get(), ModEntities.MERKAVA_MK2.get(), ModEntities.MERKAVA_MK3.get(),
                ModEntities.VN20.get(), ModEntities.LUCHS_A1.get(), ModEntities.EITAN.get(),
                ModEntities.TYPE92B.get(), ModEntities.TPZ1_FUCHS.get(), ModEntities.VAB.get(),
                ModEntities.SPYDER_AIO.get());
        // 每批只放三辆，避免长车身、炮管或履带与邻车的碰撞干扰测量。
        for (int start = 0; start < types.size(); start += 3) {
            var batch = types.subList(start, Math.min(start + 3, types.size()));
            boolean lastBatch = start + batch.size() == types.size();
            test.runAfterDelay(1 + start / 3 * 60L, () -> {
                var vehicles = new ArrayList<VehicleEntity>();
                for (var type : batch) vehicles.add(test.spawn(type, 5 + 6 * vehicles.size(), 2, 11));
                test.runAfterDelay(30, () -> {
                    for (var vehicle : vehicles) checkDrive(test, vehicle);
                    if (lastBatch) test.runAfterDelay(21, test::succeed);
                });
            });
        }
    }

    private static void checkDrive(GameTestHelper test, VehicleEntity vehicle) {
        var physics = VehiclePhysics.INSTANCE;
        if (!vehicle.isAlive() || !physics.hasBody(vehicle) || GroundDrive.spec(vehicle) == null)
            test.fail("Missing ground physics on " + vehicle);
        var state = physics.renderState(vehicle);
        if (vehicle.getOBBs().isEmpty() || !state.finite() || !Double.isFinite(vehicle.getY()))
            test.fail("Invalid bounds on " + vehicle);
        if (vehicle.computed().getEngineType() == EngineType.TRACK) {
            var tracked = state.getTracked();
            if (tracked == null || tracked.getLeft().getVisibleCount() <= 0
                    || tracked.getRight().getVisibleCount() <= 0
                    || tracked.getLeft().getPlaneX() <= 0 || tracked.getRight().getPlaneX() >= 0)
                test.fail("Missing physical track snapshot on " + vehicle);
        }
        var driver = test.spawn(EntityType.ARMOR_STAND, 11, 3, 11);
        if (!driver.startRiding(vehicle, true) || vehicle.getActiveDriver() != driver)
            test.fail("Driver seat unavailable on " + vehicle);
        vehicle.setEnergy(vehicle.getMaxEnergy());
        var origin = vehicle.position();
        var forward = vehicle.getForwardDirection();
        vehicle.processInput((short) 4); // SBW forward
        test.runAfterDelay(20, () -> {
            var drive = physics.renderState(vehicle);
            var delta = vehicle.position().subtract(origin);
            double travel = delta.x * forward.x + delta.z * forward.z;
            if (!drive.finite() || drive.getGear() <= 0 || !(travel > 0.05))
                test.fail("No forward drive on " + vehicle + ", gear=" + drive.getGear() + ", travel=" + travel);
            var tracks = state.getTracked();
            var moving = drive.getTracked();
            if (tracks != null && (moving == null
                    || Math.abs(moving.getLeft().getTravelM() - tracks.getLeft().getTravelM()) < .01
                    || Math.abs(moving.getRight().getTravelM() - tracks.getRight().getTravelM()) < .01))
                test.fail("Stationary belt on " + vehicle);
            driver.discard();
            vehicle.discard();
        });
    }

    @GameTest(template = "dr_sbw_floor", timeoutTicks = 120)
    public static void transmissionAndMounts(GameTestHelper test) {
        var tank = test.spawn(ModEntities.ZTZ99A.get(), 6, 2, 11);
        var apc = test.spawn(ModEntities.BTR90.get(), 16, 2, 11);
        var aa = test.spawn(ModEntities.NPDS114.get(), 11, 2, 18);
        test.runAfterDelay(50, () -> {
            for (VehicleEntity vehicle : new VehicleEntity[]{tank, apc, aa}) {
                if (!vehicle.isAlive() || vehicle.getTurret(0) == null || vehicle.computed().weapons().isEmpty())
                    test.fail("Missing weapons or turret on " + vehicle);
                var seat = vehicle.computed().seats().get(0);
                if (vehicle.getBonePosition(seat.getPosition(), 1f) == null)
                    test.fail("Missing seat bone on server for " + vehicle);
            }
            if (aa.computed().automationBindings().isEmpty()) test.fail("NPDS114 controller missing");
            checkTransmission(test, tank);
            checkTransmission(test, apc);
            test.succeed();
        });
    }

    private static void checkTransmission(GameTestHelper test, VehicleEntity vehicle) {
        var spec = GroundDrive.spec(vehicle);
        if (spec == null || vehicle.getTurret(1) == null) test.fail("Missing gearbox or station for " + vehicle);
        // Use the real body's spec to exercise the injected transmission with deterministic 60 Hz inputs.
        var gearbox = new GroundTransmission(spec);
        try {
            for (int gear : new int[]{1, 2, 0, -1, 0, 1}) {
                GroundDrive.command(vehicle, new DrivingState(1, DrivingState.Mode.MANUAL, Transmission.fromSbw(gear), false));
                var input = new GroundTransmissionInput(gear < 0 ? -1 : 1, 0, false, true, 0, 0, 1, 1.0 / 60);
                for (int step = 0; step < 90; step++) gearbox.step(input);
                int actual = gearbox.step(input).getGear();
                if (actual != gear) test.fail(vehicle + " expected gear " + gear + ", got " + actual);
            }
            GroundDrive.command(vehicle, new DrivingState(1, DrivingState.Mode.HARDCORE, 0, true));
            var stalled = gearbox.step(new GroundTransmissionInput(1, 0, false, true, 0, 0, 1, 1.0 / 60));
            if (stalled.getGear() != 0) test.fail("Stalled engine still in gear for " + vehicle);
        } finally {
            GroundDrive.command(vehicle, null);
        }
    }
}
