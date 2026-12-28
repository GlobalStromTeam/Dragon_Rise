package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class GroundInputGameTests {
    /** 用真实刚体加速跨过首挡边界，避免只验证静止时的怠速和挡位文字。 */
    @GameTest(template = "dr_sbw_floor", batch = "ground_rpm", timeoutTicks = 420)
    public static void movingRpmAndUpshift(GameTestHelper test) {
        var physics = VehiclePhysics.INSTANCE;
        var car = test.spawn(ModEntities.ZSL92.get(), 11, 2, 5);
        var driver = test.makeMockPlayer();
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(physics.hasBody(car), "Waiting for ZSL-92 assembly"))
                .thenExecute(() -> {
                    car.setEnergy(car.getMaxEnergy());
                    test.assertTrue(car.boardSeat(driver, 0), "Cannot board ZSL-92");
                    physics.serverInput(car, (short) 4, 1L, driver, 0L, 0L, null);
                })
                .thenWaitUntil(() -> {
                    double kmh = VehiclePowertrain.signedMps(car) * 3.6;
                    var first = VehicleGearTable.of(car)[0];
                    test.assertTrue(kmh > first.topSpeed() * 0.6 && VehiclePowertrain.gearKey(car) == 0
                                    && VehiclePowertrain.instantRpm(car) > first.shiftRpm() * 0.6,
                            "Waiting for rising first-gear RPM at " + kmh + " km/h");
                })
                .thenWaitUntil(() -> {
                    double kmh = VehiclePowertrain.signedMps(car) * 3.6;
                    var first = VehicleGearTable.of(car)[0];
                    float rpm = VehiclePowertrain.instantRpm(car);
                    test.assertTrue(kmh > first.topSpeed() && VehiclePowertrain.gearKey(car) == 1
                                    && rpm > VehiclePowertrain.specFor(car).idleRpm() && rpm < first.shiftRpm(),
                            "Waiting for RPM drop after upshift at " + kmh + " km/h, RPM=" + rpm);
                })
                .thenExecute(() -> {
                    driver.stopRiding();
                    car.discard();
                })
                .thenSucceed();
    }

    /** R1 下 W 要同时成为实体的倒车键和物理端的负油门，S 应只制动。 */
    @GameTest(template = "dr_sbw_floor", batch = "ground_input", timeoutTicks = 240)
    public static void manualReverseInput(GameTestHelper test) {
        var physics = VehiclePhysics.INSTANCE;
        var car = test.spawn(ModEntities.SANTANA.get(), 11, 2, 11);
        var driver = test.makeMockPlayer();
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(physics.hasBody(car), "Waiting for Santana assembly"))
                .thenExecute(() -> {
                    car.setEnergy(car.getMaxEnergy());
                    test.assertTrue(car.boardSeat(driver, 0), "Cannot board Santana");
                    DrivingState.accept(car, new DrivingState(driver.getId(), DrivingState.Mode.MANUAL,
                            Transmission.REVERSE, false));
                    physics.serverInput(car, (short) (4 | 32 | 256), 1L, driver, 0L, 0L, null);
                    test.assertTrue(car.backInputDown() && !car.forwardInputDown() && !car.upInputDown()
                            && !car.downInputDown() && !car.sprintInputDown(), "Expected W in R1, no shift keys");
                })
                .thenWaitUntil(() -> {
                    var output = GroundDrive.runningOutput(car);
                    test.assertTrue(output != null && output.getEffectiveThrottle() < 0 && output.getBrakeStrength() == 0,
                            "Waiting for reverse throttle");
                })
                .thenExecute(() -> {
                    physics.serverInput(car, (short) 8, 2L, driver, 0L, 0L, null);
                    test.assertTrue(car.upInputDown() && !car.backInputDown(), "Expected S to brake");
                })
                .thenWaitUntil(() -> {
                    var output = GroundDrive.runningOutput(car);
                    test.assertTrue(output != null && output.getEffectiveThrottle() == 0 && output.getBrakeStrength() > 0,
                            "Waiting for brake without throttle");
                })
                .thenExecute(() -> {
                    DrivingState.accept(car, DrivingState.RELEASED);
                    driver.stopRiding();
                    car.discard();
                })
                .thenSucceed();
    }
}
