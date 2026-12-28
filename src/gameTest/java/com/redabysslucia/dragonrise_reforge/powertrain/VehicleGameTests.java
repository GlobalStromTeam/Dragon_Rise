package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.config.server.VehicleConfig;
import com.atsuishio.superbwarfare.data.vehicle.VehicleData;
import com.atsuishio.superbwarfare.data.vehicle.subdata.EngineType;
import com.atsuishio.superbwarfare.entity.projectile.ProjectileEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.model.VehicleBoneRuntime;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveController;
import com.atsuishio.superbwarfare.physics.ground.GroundDriveInput;
import com.atsuishio.superbwarfare.physics.ground.GroundWaterState;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.joml.Vector3f;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** 真实 Forge 服务端和 Spark 物理车身。挡位请求在驾驶输入解析之后注入。 */
@GameTestHolder("dragonrise_reforge")
@PrefixGameTestTemplate(false)
public final class VehicleGameTests {
    @GameTest(batch = "roof_gunner_damage", template = "dr_sbw_floor", timeoutTicks = 1200)
    public static void roofGunners(GameTestHelper test) {
        var sequence = test.startSequence();
        var manual = List.of("amx_30b", "challenger_1_mk3", "challenger_ds", "chieftain_mk10",
                "chonmaho5", "leopard_1", "luchs_a1", "m109g", "m10booker",
                "m48ga2_448_edge", "m4a2", "merkava_mk1", "merkava_mk2", "t72b3",
                "t55a", "t80", "t80u", "zlt11", "zsd05", "zsd89a", "zsd89a_covered", "zsl10",
                "ztd05", "ztz59a", "ztz96a");
        var enclosed = List.of("2s25m", "k1a1", "m1a2sepv2", "t90mh", "vt4a1", "ztz99bh",
                "cm34", "m1128", "m1a2sepv1", "ztz99a", "ztz99ah");
        var types = new ArrayList<>(manual);
        types.addAll(enclosed);
        var failures = new ArrayList<String>();
        for (String id : types) {
            var type = ModEntities.REGISTRY.getEntries().stream().filter(e -> e.getId().getPath().equals(id))
                    .findFirst().orElseThrow().get();
            class Mount {
                VehicleEntity vehicle;
            }
            var mount = new Mount();
            sequence.thenExecuteAfter(3, () -> mount.vehicle = (VehicleEntity) test.spawn(type, 11, 2, 11))
                    .thenExecuteAfter(18, () -> {
                var vehicle = mount.vehicle;
                if (vehicle.getOBBs().isEmpty()) test.fail("Missing armor on " + id);
                var gunner = test.spawn(EntityType.HUSK, 11, 5, 11);
                gunner.setBaby(false);
                gunner.setNoAi(true);
                int gunSeat = id.equals("k1a1") ? 3 : 1;
                if (!vehicle.boardSeat(gunner, gunSeat) || !vehicle.hasWeapon(gunSeat))
                    test.fail("Cannot operate secondary weapon on " + id);
                boolean protectedSeat = enclosed.contains(id);
                if (vehicle.getSeatIndex(gunner) != gunSeat || vehicle.isEnclosed(gunner) != protectedSeat
                        || vehicle.hidePassenger(gunner) != protectedSeat || !vehicle.isEnclosed(0))
                    test.fail("Incorrect crew protection on " + id);
                if (protectedSeat) {
                    vehicle.positionRider(gunner, Entity::setPos);
                } else {
                    var gun = vehicle.firstControlledTurret(gunSeat);
                    if (gun == null) test.fail("Missing gun mount on " + id);
                    String parent = gun.getDef().getParent();
                    var hatch = gunnerInMount(vehicle, gunner, parent);
                    gunner.setYRot(70);
                    gunner.setYBodyRot(40);
                    // Main turret angles are owned by the physics engine. Exercise secondary yaw directly.
                    float yaw = gun.getYaw();
                    if (gun != vehicle.mainTurretRuntime()) gun.setYaw(yaw + 90);
                    var moved = gunnerInMount(vehicle, gunner, parent);
                    if (!(moved.distanceSquared(hatch) <= 1e-8) || gunner.getYRot() != 70 || gunner.yBodyRot != 40)
                        test.fail("Gunner moved on " + id + ": local offset=" + moved.distance(hatch)
                                + ", yaw=" + gunner.getYRot() + ", body=" + gunner.yBodyRot);
                    gun.setYaw(yaw);
                }
                // SBW rewinds from xOld/yOld/zOld. The initial seat teleport is not target velocity.
                gunner.xOld = gunner.getX();
                gunner.yOld = gunner.getY();
                gunner.zOld = gunner.getZ();
                float health = gunner.getHealth();
                var shot = new ProjectileEntity(test.getLevel());
                if (protectedSeat) {
                    // Even a direct hit must be absorbed by the enclosed seat.
                    shot.performDamage(gunner, 8, false);
                } else {
                    // Simulate a server bullet tick before a moving suspension changes the target height.
                    shot.setDamage(8);
                    shot.setVelocity(6);
                    shot.setPos(gunner.position().add(5, 1.62, 0));
                    shot.setDeltaMovement(-6, 0, 0);
                    var shooter = test.spawn(EntityType.ARMOR_STAND, 11, 5, 11);
                    shooter.setPos(shot.position().add(1, -1.62, 0));
                    shot.setOwner(shooter);
                    if (!test.getLevel().addFreshEntity(shot)) test.fail("Cannot spawn bullet on " + id);
                    test.getLevel().tickNonPassenger(shot);
                    shooter.discard();
                }
                boolean damaged = gunner.getHealth() < health;
                if (damaged == protectedSeat) failures.add(id);
                shot.discard();
                gunner.discard();
                vehicle.discard();
            });
        }
        sequence.thenExecute(() -> {
            if (!failures.isEmpty()) test.fail("Unexpected gunner damage on " + failures);
        }).thenSucceed();
    }

    // Seat bones use the physics snapshot, which may already be ahead of the entity's tick position.
    private static Matrix4d roofFrame(VehicleEntity vehicle, String parent) {
        if (parent.isBlank()) return VehicleBoneRuntime.modelToWorld(vehicle, 1f);
        return vehicle.getBoneTransform(vehicle.turretRuntime(parent).getDef().getYawBone(), 1f);
    }

    private static Vector3d gunnerInMount(VehicleEntity vehicle, Entity gunner, String parent) {
        double yOffset = VehicleConfig.getPassengerYOffset(gunner.getType());
        for (int sample = 0; sample < 5; sample++) {
            var mount = roofFrame(vehicle, parent);
            vehicle.positionRider(gunner, Entity::setPos);
            // Spark can publish another physics pose between the two reads.
            if (mount.equals(roofFrame(vehicle, parent), 1e-12))
                return mount.invert().transformPosition(new Vector3d(
                        gunner.getX(), gunner.getY() - yOffset, gunner.getZ()));
        }
        throw new IllegalStateException("Unstable gun mount sample on " + vehicle);
    }

    @GameTest(batch = "front_step", template = "dr_sbw_floor", timeoutTicks = 1200)
    public static void climbFrontStep(GameTestHelper test) {
        // 一格高的平台。留出助跑距离，逐车测试，避免相邻车辆的物理地形相互干扰。
        for (int x = 0; x < 22; x++)
            for (int z = 0; z < 22; z++) {
                test.setBlock(x, 1, z, Blocks.STONE);
                test.setBlock(x, 2, z, Blocks.STONE);
                if (z >= 14) test.setBlock(x, 3, z, Blocks.OBSIDIAN);
            }
        var sequence = test.startSequence().thenIdle(20);
        for (var type : List.of(ModEntities.ZTZ99A.get(), ModEntities.LEOPARD_1.get(), ModEntities.EITAN.get())) {
            class Run {
                VehicleEntity vehicle;
                Entity driver;
                Vec3 origin;
                Vector3f forward;
            }
            var run = new Run();
            sequence.thenExecuteAfter(15, () -> run.vehicle = test.spawn(type, 11, 3, 6))
                    .thenExecuteAfter(40, () -> {
                        var vehicle = run.vehicle;
                        run.driver = test.spawn(EntityType.ARMOR_STAND, 2, 4, 2);
                        if (!vehicle.boardSeat(run.driver, 0) || vehicle.getActiveDriver() != run.driver)
                            test.fail("Cannot board " + vehicle);
                        vehicle.setEnergy(vehicle.getMaxEnergy());
                        run.origin = vehicle.position();
                        run.forward = vehicle.getForwardDirection();
                    }).thenWaitUntil(() -> {
                        var vehicle = run.vehicle;
                        vehicle.processInput((short) 4);
                        var delta = vehicle.position().subtract(run.origin);
                        double travel = delta.x * run.forward.x + delta.z * run.forward.z;
                        test.assertBlockPresent(Blocks.OBSIDIAN, 11, 3, 14);
                        if (travel < 10 || delta.y <= 0.5)
                            test.fail("Waiting for " + vehicle + ", travel=" + travel + ", rise=" + delta.y);
                        System.out.println("Step cleared by " + vehicle + ", travel=" + travel + ", rise=" + delta.y);
                        run.driver.discard();
                        vehicle.discard();
                    });
        }
        sequence.thenSucceed();
    }

    @GameTest(template = "dr_sbw_floor", timeoutTicks = 4200)
    public static void armorRunningGear(GameTestHelper test) {
        List<EntityType<?>> types = new ArrayList<>();
        for (var entry : ModEntities.REGISTRY.getEntries()) {
            if (VehicleData.getDefault(entry.get()).getPhysics().getTracked() != null)
                types.add(entry.get());
        }
        // Bkan 1C 仅保留数据，ModEntities 暂未注册实体，由 VehicleDataTest 校验。
        if (types.size() < 84) test.fail("Expected at least 84 registered tracked vehicles, found " + types.size());
        types.addAll(List.of(ModEntities.LUCHS_A1.get(), ModEntities.EITAN.get(),
                ModEntities.TYPE92B.get(), ModEntities.TPZ1_FUCHS.get(), ModEntities.VAB.get(),
                ModEntities.SPYDER_AIO.get()));
        // Spark 可能跳过过载的物理步。上一批实际完成行驶并清场，再放下一批。
        var sequence = test.startSequence();
        for (int start = 0; start < types.size(); start += 3) {
            var batch = types.subList(start, Math.min(start + 3, types.size()));
            var vehicles = new ArrayList<VehicleEntity>();
            var checks = new ArrayDeque<Runnable>();
            sequence.thenExecuteAfter(6, () -> {
                for (var type : batch) {
                    var entity = test.spawn(type, 5 + 6 * vehicles.size(), 2, 11);
                    if (entity instanceof VehicleEntity vehicle) vehicles.add(vehicle);
                    else test.fail("Expected vehicle for " + type);
                }
            }).thenIdle(30).thenWaitUntil(() -> {
                // Spark attaches the body before publishing the first track snapshot.
                var physics = VehiclePhysics.INSTANCE;
                for (var vehicle : vehicles) {
                    test.assertTrue(physics.hasBody(vehicle), "Waiting for ground physics on " + vehicle);
                    if (vehicle.computed().getEngineType() == EngineType.TRACK)
                        test.assertTrue(physics.renderState(vehicle).getTracked() != null,
                                "Waiting for track snapshot on " + vehicle);
                }
            }).thenExecute(() -> {
                for (var vehicle : vehicles) checks.add(startDrive(test, vehicle));
            }).thenWaitUntil(() -> {
                while (!checks.isEmpty()) {
                    checks.element().run();
                    checks.remove();
                }
            });
        }
        sequence.thenSucceed();
    }

    private static Runnable startDrive(GameTestHelper test, VehicleEntity vehicle) {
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
        // GroundEngine 冷启动默认需 28 刻，Puma 需 33 刻。以实际牵引和行程判定启动成功。
        return () -> {
            var drive = physics.renderState(vehicle);
            var delta = vehicle.position().subtract(origin);
            double travel = delta.x * forward.x + delta.z * forward.z;
            var output = GroundDrive.runningOutput(vehicle);
            if (!drive.finite() || output == null || output.getEffectiveThrottle() <= 0 || !(travel > 0.05))
                test.fail("No forward drive on " + vehicle + ", output=" + output + ", travel=" + travel);
            var tracks = state.getTracked();
            var moving = drive.getTracked();
            if (tracks != null && (moving == null
                    || Math.abs(moving.getLeft().getTravelM() - tracks.getLeft().getTravelM()) < .01
                    || Math.abs(moving.getRight().getTravelM() - tracks.getRight().getTravelM()) < .01))
                test.fail("Stationary belt on " + vehicle);
            driver.discard();
            vehicle.discard();
        };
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
        // 用真实车身配置检查物理子步的目标速度。新快照不再从控制器返回挡位序号。
        var gearbox = new GroundDriveController(spec);
        try {
            for (int gear : new int[]{1, 2, 0, -1, 0, 1}) {
                int slot = Transmission.fromSbw(gear);
                GroundDrive.command(vehicle, new DrivingState(1, DrivingState.Mode.MANUAL, slot, false));
                var input = input(gear < 0 ? -1 : 1);
                for (int step = 0; step < 180; step++) gearbox.step(input);
                var actual = gearbox.step(input);
                var entry = VehicleGearTable.at(VehicleGearTable.of(vehicle, gear < 0), Transmission.index(slot));
                double top = gear < 0 ? spec.getMaxReverseSpeedMps() : spec.getMaxForwardSpeedMps();
                double cap = VehiclePowertrain.specFor(vehicle).maxRpm() / entry.rpmPerKmh() / 3.6;
                double expected = Integer.signum(gear) * Math.min(top, cap);
                if (!(Math.abs(actual.getTargetSpeedMps() - expected) < .01)
                        || (gear == 0 ? actual.getDriveForceN() != 0 : !(actual.getDriveForceN() > 0)))
                    test.fail(vehicle + " expected gear " + gear + " at " + expected + " m/s, got " + actual);
            }
            GroundDrive.command(vehicle, new DrivingState(1, DrivingState.Mode.HARDCORE, 0, true));
            var stalled = gearbox.step(input(1));
            if (stalled.getDriveForceN() != 0 || stalled.getTargetSpeedMps() != 0)
                test.fail("Stalled engine still driving " + vehicle);
        } finally {
            GroundDrive.command(vehicle, null);
        }
    }

    private static GroundDriveInput input(double throttle) {
        return new GroundDriveInput(throttle, 0, false, true, 0, 0, 1, 1.0 / 60,
                new GroundWaterState(), 1, Double.POSITIVE_INFINITY, 0, false);
    }
}
