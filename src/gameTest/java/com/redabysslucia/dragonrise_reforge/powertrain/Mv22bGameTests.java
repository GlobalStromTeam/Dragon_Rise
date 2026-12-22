package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsModel;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;

@GameTestHolder("dragonrise_reforge")
@PrefixGameTestTemplate(false)
public final class Mv22bGameTests {
    @GameTest(batch = "mv22b", template = "dr_sbw_floor", timeoutTicks = 300)
    public static void osprey(GameTestHelper test) {
        var plane = test.spawn(ModEntities.MV22B.get(), 11, 2, 11);
        test.startSequence().thenExecuteAfter(22, () -> {
            if (plane.getCurrentEngineType() != EngineType.HELICOPTER
                    || plane.getPhysicsModelOverride() != VehiclePhysicsModel.HELICOPTER_MULTIBODY
                    || !VehiclePhysicsApi.hasBody(plane)) test.fail("Missing vertical takeoff physics");
            if (plane.getMaxPassengers() != 12 || plane.getOBBs().isEmpty()) test.fail("Missing MV-22B data");
            var eyes = new HashSet<Vec3>();
            for (int i = 0; i < 12; i++) {
                var crew = test.spawn(EntityType.HUSK, 11, 5, 11);
                crew.setNoAi(true);
                crew.setBaby(false);
                if (!plane.boardSeat(crew, i) || plane.getSeatIndex(crew) != i || !plane.isEnclosed(i))
                    test.fail("Cannot board MV-22B seat " + i);
                // VehicleCameraUtils is client-only. Resolve the configured bones on the server skeleton.
                var camera = plane.getSeat(i).getCameraPos();
                var eye = plane.getBonePosition(camera.getPosition(), 1f);
                var seat = plane.getBonePosition(plane.getSeat(i).getPosition(), 1f);
                if (eye == null || seat == null || !eyes.add(eye) || !plane.seatHasThirdPersonBone(i)
                        || Math.abs(eye.distanceTo(seat) - (i < 2 ? 1.36 : 1.28)) > 0.05)
                    test.fail("Invalid MV-22B camera " + i + " " + eye);
            }
            plane.toggleChangeMode();
        }).thenExecuteAfter(30, () -> {
            if (plane.getCurrentEngineType() != EngineType.AIRCRAFT
                    || plane.getPhysicsModelOverride() != VehiclePhysicsModel.FIXED_WING_MULTIBODY
                    || !VehiclePhysicsApi.hasBody(plane)) test.fail("Missing airplane physics");
            plane.toggleChangeMode();
        }).thenExecuteAfter(30, () -> {
            if (plane.getCurrentEngineType() != EngineType.HELICOPTER
                    || plane.getPhysicsModelOverride() != VehiclePhysicsModel.HELICOPTER_MULTIBODY
                    || !VehiclePhysicsApi.hasBody(plane) || plane.getSynchedGearRot() != 0f)
                test.fail("Unable to restore vertical landing configuration");
            for (var rider : plane.getPassengers()) rider.discard();
            plane.discard();
        }).thenSucceed();
    }
}
