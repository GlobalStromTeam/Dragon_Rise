package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaternionf;
import org.joml.Vector3f;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class AutoRightingGameTests {
    @GameTest(template="dr_sbw_floor", batch="auto_righting", timeoutTicks=540)
    public static void invertedTank(GameTestHelper test) {
        recover(test, test.spawn(ModEntities.T72B3.get(),11,2,11), 180, false);
    }

    @GameTest(template="dr_sbw_floor", batch="auto_righting", timeoutTicks=540)
    public static void invertedSedan(GameTestHelper test) {
        recover(test, test.spawn(ModEntities.SANTANA.get(),11,2,11), 180, false);
    }

    @GameTest(template="dr_sbw_floor", batch="auto_righting", timeoutTicks=540)
    public static void occupiedAmphibiousVehicle(GameTestHelper test) {
        recover(test, test.spawn(ModEntities.BMP3.get(),11,2,11), 95, true);
    }

    private static void recover(GameTestHelper test, VehicleEntity car, int angle, boolean occupied) {
        var physics=VehiclePhysics.INSTANCE;
        var occupant=occupied ? test.makeMockPlayer() : null;
        var id=car.getUUID();
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(physics.hasBody(car) && physics.isGrounded(car),"Waiting for chassis"))
                .thenExecute(() -> {
                    // Only the fixture resets the assembly to create the initial accident.
                    physics.releaseEntity(car);
                    GroundDrive.unbind(car);
                    car.setPhysicsRotation(null);
                    car.setPhysicsRotationO(null);
                    car.setDeltaMovement(Vec3.ZERO);
                    car.setBodyRotationDirect(new Quaternionf().rotationZ((float)Math.toRadians(angle)));
                    car.setPos(car.getX(),car.getY()+3.1,car.getZ());
                    if (occupied) test.assertTrue(car.boardSeat(occupant,0),"Driver could not board");
                })
                .thenExecuteAfter(8, () -> test.assertTrue(up(car)<.3,"Fixture did not overturn"))
                .thenWaitUntil(() -> test.assertTrue(up(car)>.94 && physics.isGrounded(car)
                        && physics.worldVelocityMps(car).length()<.65,"Waiting for automatic recovery: up="+up(car)+", contact="+physics.isGrounded(car)+", velocity="+physics.worldVelocityMps(car)+", position="+car.position()))
                .thenExecuteAfter(15, () -> {
                    test.assertTrue(up(car)>.94 && car.isAlive() && car.getUUID().equals(id),"Unstable recovery");
                    test.assertTrue(physics.currentRotation(car).transformPositiveZ(new Vector3f()).z>.94,"Heading lost");
                    if (occupied) test.assertTrue(car.getSeatIndex(occupant)==0,"Driver ejected");
                    car.discard();
                }).thenSucceed();
    }

    private static float up(VehicleEntity v) {
        var rotation=VehiclePhysics.INSTANCE.currentRotation(v);
        return rotation==null ? -1 : rotation.transformPositiveY(new Vector3f()).y;
    }
}

