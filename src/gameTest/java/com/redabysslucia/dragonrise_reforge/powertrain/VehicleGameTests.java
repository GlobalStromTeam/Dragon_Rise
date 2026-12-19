package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.ground.GroundTransmission;
import com.atsuishio.superbwarfare.physics.ground.GroundTransmissionInput;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** 真实 Forge 服务端和 Spark 物理车身。挡位请求在驾驶输入解析之后注入。 */
@GameTestHolder("dragonrise_reforge")
@PrefixGameTestTemplate(false)
public final class VehicleGameTests {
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
