package com.redabysslucia.dragonrise_reforge.powertrain;

import com.atsuishio.superbwarfare.api.physics.VehiclePhysicsApi;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.RCEntity;
import com.atsuishio.superbwarfare.entity.vehicle.remote.RemoteControl;
import com.atsuishio.superbwarfare.init.ModItems;
import com.atsuishio.superbwarfare.item.misc.MonitorItem;
import com.atsuishio.superbwarfare.physics.VehiclePhysics;
import com.mojang.authlib.GameProfile;
import com.redabysslucia.dragonrise_reforge.entities.Mv22bEntity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Server-side aircraft controls and gear state. Renderable bones are checked separately. */
@GameTestHolder("dragonrise_reforge")
@PrefixGameTestTemplate(false)
public final class LandingGearGameTests {
    private static final short GEAR_KEY = 0x10;
    private static final BlockPos AIR_START = new BlockPos(8, 300, 8);

    private static Player board(GameTestHelper test, VehicleEntity plane) {
        if (plane instanceof RCEntity drone) {
            // The 1.20.1 GameTest mock does not have a channel for Forge's login handshake.
            // SBW needs a ServerPlayer for binding, but no client connection for this test.
            var server = test.getLevel().getServer();
            var operator = new ServerPlayer(server, test.getLevel(),
                    new GameProfile(UUID.randomUUID(), "gear_operator"));
            operator.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), operator) {
                @Override public void send(Packet<?> packet, PacketSendListener listener) {}
            };
            operator.moveTo(plane.getX() + 3, plane.getY(), plane.getZ(), 0, 0);
            var hand = InteractionHand.MAIN_HAND;
            var monitor = (MonitorItem) ModItems.MONITOR.get();
            operator.setItemInHand(hand, new ItemStack(monitor));
            monitor.bindTo(drone, operator, hand);
            // Bind within range, then leave the operator body clear of the wings and the runway.
            var station = test.absolutePos(new BlockPos(2, 3, 2));
            operator.moveTo(station.getX() + 0.5, station.getY(), station.getZ() + 0.5, 0, 0);
            if (!RemoteControl.startSession(operator, drone, hand))
                test.fail("Cannot start remote control " + plane.getType());
            return operator;
        }
        var pilot = test.makeMockPlayer();
        if (!plane.boardSeat(pilot, 0)) test.fail("Cannot board " + plane.getType());
        return pilot;
    }

    // Pairwise distances cancel the aircraft's translation and rotation during flight.
    private static double[] gearShape(VehicleEntity plane) {
        var bones = plane.computed().getObb().stream().map(b -> b.getBone())
                .filter(name -> name != null && name.startsWith("obb_gear_")).toList();
        if (bones.isEmpty()) return new double[0];
        var runtime = plane.getBoneRuntime();
        if (!runtime.allowedSyncedBones().containsAll(plane.computed().getSyncedBones()))
            throw new IllegalStateException("Rejected gear bone on " + plane.getType());
        var boxes = runtime.worldCubes(bones, 1f);
        var distances = new double[bones.size() * (bones.size() - 1) / 2];
        int n = 0;
        for (int i = 0; i < bones.size(); i++) {
            var list = boxes.get(bones.get(i));
            if (list == null || list.isEmpty())
                throw new IllegalStateException("Missing " + bones.get(i) + " on " + plane.getType());
            for (int j = 0; j < i; j++)
                distances[n++] = list.get(0).getCenter().distanceTo(boxes.get(bones.get(j)).get(0).getCenter());
        }
        return distances;
    }

    // A single runway keeps all 41 aircraft inside the same loaded physics region.
    @GameTest(batch = "aircraft_gear", template = "dr_sbw_floor", timeoutTicks = 16000)
    public static void retractableAircraft(GameTestHelper test) {
        List<EntityType<? extends VehicleEntity>> types = List.of(
                ModEntities.SHUANGWEIXIE.get(),
                ModEntities.AV8B.get(), ModEntities.F16C.get(), ModEntities.J10C.get(),
                ModEntities.J11.get(), ModEntities.J15T.get(), ModEntities.J20.get(),
                ModEntities.J20VTOL.get(), ModEntities.J35.get(), ModEntities.JF17.get(),
                ModEntities.REFALEAA.get(), ModEntities.SU24M.get(), ModEntities.syy651.get(),
                ModEntities.TJGC.get(),
                ModEntities.F14.get(), ModEntities.J10.get(), ModEntities.Q5.get(),
                ModEntities.J8.get(),
                ModEntities.EF2000.get(), ModEntities.EMB314.get(), ModEntities.F15E.get(),
                ModEntities.F35B.get(), ModEntities.FA18E.get(), ModEntities.J16.get(),
                ModEntities.JAS39E.get(),
                ModEntities.JH7.get(), ModEntities.MIG29M.get(), ModEntities.MIRAGE2000.get(),
                ModEntities.REFALE.get(), ModEntities.SU25.get(), ModEntities.SU30SM.get(),
                ModEntities.A6M2.get(), ModEntities.BF109G2.get(), ModEntities.BF109G6.get(),
                ModEntities.IL2M3.get(), ModEntities.P51D.get(), ModEntities.SPITFIRE_MK9.get(),
                ModEntities.YAK3.get(),
                ModEntities.MV22B.get(), ModEntities.IK_FIGHTCAT.get(), ModEntities.IK_LOCUST.get());
        var sequence = test.startSequence();
        for (var type : types) {
            var run = new Object() { VehicleEntity plane; Player pilot; int tick; double[] retracted; };
            sequence.thenExecuteAfter(4, () -> run.plane = test.spawn(type, 11, 2, 11))
                    .thenIdle(30)
                    // The MV-22B ignores mode changes until Spark has attached the initial body.
                    .thenWaitUntil(() -> test.assertTrue(VehiclePhysicsApi.hasBody(run.plane),
                            "Waiting for initial airframe " + type))
                    .thenExecute(() -> {
                        System.out.println("Gear check " + type);
                        // Mode changes need an active driver. Bind the drone's monitor before takeoff.
                        if (run.plane instanceof Mv22bEntity || run.plane instanceof RCEntity)
                            run.pilot = board(test, run.plane);
                        if (run.plane instanceof Mv22bEntity osprey) osprey.toggleChangeMode();
                    })
                    .thenExecuteAfter(type == ModEntities.MV22B.get() ? 35 : 5, () -> {
                        if (run.plane.isWreck() || run.plane.getSynchedGearRot() != 0f)
                            test.fail("Gear not deployed on spawn " + type);
                    })
                    .thenWaitUntil(() -> test.assertTrue(VehiclePhysicsApi.hasBody(run.plane),
                            "Waiting for airframe " + type))
                    .thenExecute(() -> {
                        var start = test.absolutePos(AIR_START);
                        // The next native assembly must start at altitude. Moving only the
                        // Minecraft entity leaves the existing Bullet body on the runway.
                        VehiclePhysics.INSTANCE.releaseEntity(run.plane);
                        run.plane.moveTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0, 0);
                    })
                    .thenExecuteAfter(10, () -> {
                        if (run.pilot == null) run.pilot = board(test, run.plane);
                        if (run.plane instanceof RCEntity && run.plane.getActiveDriver() != run.pilot)
                            test.fail("Remote control lost after moving " + type);
                        run.plane.setEnergy(1000000);
                    })
                    .thenWaitUntil(() -> test.assertTrue(!run.plane.onGround() && VehiclePhysicsApi.hasBody(run.plane)
                                    && (type == ModEntities.IK_FIGHTCAT.get() || type == ModEntities.IK_LOCUST.get()
                                    || run.plane.getY() < test.absolutePos(AIR_START).getY() - 2),
                            "Waiting for air physics " + type));

            for (boolean closing : new boolean[]{true, false}) {
                // Use the driver's actual input. The physics worker may run slower than GameTest ticks.
                sequence.thenExecute(() -> VehiclePhysics.INSTANCE.serverInput(
                                run.plane, GEAR_KEY, ++run.tick, run.pilot, 0L, 0L, null))
                        .thenExecuteAfter(1, () -> VehiclePhysics.INSTANCE.serverInput(
                                run.plane, (short) 0, ++run.tick, run.pilot, 0L, 0L, null))
                        .thenWaitUntil(() -> {
                            float closed = run.plane.getSynchedGearRot();
                            test.assertTrue(run.plane.getGearUp() == closing && closed > 0f && closed < 1f,
                                    "Expected moving gear " + type + " closing=" + closing + " closed=" + closed);
                        })
                        .thenWaitUntil(() -> {
                            float closed = run.plane.getSynchedGearRot();
                            test.assertTrue(closed == (closing ? 1f : 0f),
                                    "Incomplete gear travel " + type + " closing=" + closing + " closed=" + closed);
                        })
                        .thenExecute(() -> {
                            if (run.plane.isWreck() || !VehiclePhysicsApi.hasBody(run.plane) || run.plane.onGround())
                                test.fail("Lost flight before completing gear travel " + type + " at " + run.plane.position());
                            System.out.println((closing ? "Retract " : "Extend ") + type + " "
                                    + run.plane.position() + " " + run.plane.getSynchedGearRot());
                        })
                        .thenExecuteAfter(4, () -> {
                            test.assertTrue(run.plane.getSynchedGearRot() == (closing ? 1f : 0f), "Unstable gear " + type);
                            var shape = gearShape(run.plane);
                            if (closing) run.retracted = shape;
                            else if (shape.length > 0) {
                                double change = 0;
                                for (int i = 0; i < shape.length; i++)
                                    change = Math.max(change, Math.abs(shape[i] - run.retracted[i]));
                                test.assertTrue(change > 0.01, "Stationary gear hitboxes on " + type);
                            }
                        });
            }
            sequence.thenExecute(() -> {
                if (run.plane instanceof RCEntity drone) {
                    RemoteControl.endSession(drone);
                    run.pilot.discard();
                } else {
                    run.pilot.stopRiding();
                }
                run.plane.discard();
            });
        }
        sequence.thenSucceed();
    }
}
