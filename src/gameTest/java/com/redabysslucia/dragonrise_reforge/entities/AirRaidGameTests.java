package com.redabysslucia.dragonrise_reforge.entities;

import com.atsuishio.superbwarfare.entity.projectile.SmallRocketEntity;
import com.redabysslucia.dragonrise_reforge.entities.projectile.V750Entity;
import com.atsuishio.superbwarfare.entity.vehicle.Ac130hEntity;
import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.authlib.GameProfile;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.projectile.Gb500Entity;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class AirRaidGameTests {
    private static UUID owner;
    private static boolean rocket, bomb;

    @GameTest(template = "dr_sbw_floor", batch = "ai_air_defense", timeoutTicks = 470)
    public static void s75SupportLock(GameTestHelper test) {
        var player = player(test);
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(11, 3, 4));
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPosition(pos.getCenter());
        level.getServer().getCommands().performPrefixedCommand(source, "function dragonrise_reforge:spawn/s75_dvina");
        var sites = level.getEntitiesOfClass(S75DvinaEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(3));
        test.assertTrue(sites.size() == 1, "Missing S-75");
        var site = sites.get(0);
        var enemy = (TerroristEntity) site.getNthEntity(0);
        test.assertTrue(enemy != null && site.getAmmoCount("AAMissile") == 1, "S-75 lacks crew or missile");
        var state = new Object() { Ac130hEntity ac; int tick; };
        test.onEachTick(() -> {
            if (++state.tick < 20) return;
            if (state.ac == null) {
                state.ac = AirSupport.call(player, 22);
                if (state.ac == null) return;
                var gunner = (PeacekeeperEntity) state.ac.getNthEntity(2);
                test.assertTrue(LauncherAttackGoal.targetFor(enemy, gunner) == null, "Infantry AA range changed");
                test.assertTrue(!AirSupport.eligible(state.ac, gunner, enemy, state.ac.getShootPos(2, 1)),
                        "Would fire next to a player");
            }
            for (var m : level.getEntitiesOfClass(V750Entity.class, site.getBoundingBox().inflate(90))) {
                if (m.getOwner() != enemy) continue;
                test.assertTrue(state.ac.getStringUUID().equals(m.getTargetUUID()) && site.getAmmoCount("AAMissile") == 0,
                        "Expected a crew-fired V-750 targeting the native support aircraft");
                m.discard();
                enemy.discard();
                site.discard();
                AirSupport.dismiss(state.ac);
                remove(player);
                test.succeed();
                return;
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "ai_crew", timeoutTicks = 100)
    public static void pilotCleanup(GameTestHelper test) {
        var v = test.spawn(ModEntities.MI24P.get(), 10, 3, 10);
        test.assertTrue(BattleOrders.crew(v, false) && !BattleOrders.crew(v, false), "Seat ownership");
        var pilot = (TerroristEntity) v.getActiveDriver();
        test.assertTrue(!AirRaid.dismiss(v) && !v.isRemoved(), "Removed an external vehicle");
        v.processInput((short) 4);
        v.mouseInput(1, 1);
        pilot.stopRiding();
        test.assertTrue(!v.forwardInputDown() && v.getMouseMoveSpeedX() == 0 && v.getMouseMoveSpeedY() == 0, "Stale inputs");
        pilot.discard();
        v.discard();
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "ai_support", timeoutTicks = 1440)
    public static void gunship(GameTestHelper test) {
        var p = player(test);
        var state = new Object() { Ac130hEntity ac; int tick, start; Vec3 center; TerroristEntity a, b; boolean crossed; };
        test.onEachTick(() -> {
            int t = state.tick++;
            if (t < 20) return;
            if (state.ac == null) {
                state.ac = AirSupport.call(p, 60);
                if (state.ac == null) {
                    if (t > 100) {
                        remove(p);
                        test.fail("Cannot spawn AC-130");
                    }
                    return;
                }
                state.center = p.position();
                assertNative(test, state.ac, state.center);
                state.start = t;
                p.setPos(p.position().add(0, 0, 18));
                state.a = test.spawn(ModEntities.TERRORIST.get(), 5, 2, 5);
                state.a.setNoAi(true);
                state.b = test.spawn(ModEntities.TERRORIST_DRIVER.get(), 19, 2, 6);
                state.b.setNoAi(true);
                test.assertTrue(AirSupport.call(p, 60) == null, "Duplicate aircraft");
            }
            var ac = state.ac;
            state.crossed |= ac.getX() > state.center.x + 20;
            if (!ac.isRemoved()) {
                test.assertTrue(Math.abs(ac.position().subtract(state.center).horizontalDistance() - 150) < 25
                        && Math.abs(ac.getY() - state.center.y - 150) < 25, "Gunship left the support area " + t + " delta=" + ac.position().subtract(state.center));
                test.assertTrue(ac.getLoiterActive() && Math.abs(ac.getLoiterCenterX() - state.center.x) < .01
                        && Math.abs(ac.getLoiterCenterZ() - state.center.z) < .01, "Orbit center moved");
            }
            if (ac.isRemoved() || t > 1370) {
                remove(p);
                test.assertTrue(!state.a.isAlive() && !state.b.isAlive(), "Did not destroy both contacts");
                test.assertTrue(ac.isRemoved() && state.crossed && t - state.start >= 1198 && !ac.isVehicle(),
                        "No orbit, early exit or orphaned crew " + t);
                test.succeed();
            }
        });
    }


    private static void assertNative(GameTestHelper test, Ac130hEntity ac, Vec3 center) {
        test.assertTrue(ac.getType().clientTrackingRange() * 16 >= 150, "Tracking range too short");
        test.assertTrue(ac.getType() == com.atsuishio.superbwarfare.init.ModEntities.AC_130H.get()
                && "superbwarfare:ac_130h".equals(net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(ac.getType()).toString()),
                "Wrong AC-130 registry id");
        test.assertTrue(ac.getY() == center.y + 150 && ac.position().subtract(center).horizontalDistance() == 150
                && ac.getLoiterRadius() == 150 && ac.getLoiterActive() && Math.abs(ac.getLoiterCenterY() - ac.getY()) < .01,
                "Wrong support orbit");
        test.assertTrue(ac.getActiveDriver() instanceof PeacekeeperEntity && ac.getNthEntity(2) instanceof PeacekeeperEntity
                && "Bofors".equals(ac.getGunName(2)), "Native crew or gun seat mismatch");
    }

    @GameTest(template = "dr_sbw_floor", batch = "support_airport", timeoutTicks = 230)
    public static void airport(GameTestHelper test) {
        var p = player(test);
        p.setPos(p.getX(), 144, p.getZ());
        var ac = AirSupport.call(p, 6);
        test.assertTrue(ac != null, "Cannot call at Y=144");
        assertNative(test, ac, p.position());
        test.assertTrue(ac.getY() == 294, "Spawn height clamped");
        var start = ac.position();
        remove(p);
        test.runAfterDelay(90, () -> test.assertTrue(!ac.isRemoved() && ac.distanceToSqr(start) > 9,
                "Flight did not continue outside player simulation"));
        test.runAfterDelay(130, () -> {
            test.assertTrue(ac.isRemoved() && !ac.isVehicle(), "Airport flight or crew leaked");
            test.succeed();
        });
    }

    @SubscribeEvent
    public static void fired(EntityJoinLevelEvent event) {
        if (owner == null || !(event.getEntity() instanceof net.minecraft.world.entity.projectile.Projectile p)
                || p.getOwner() == null || !owner.equals(p.getOwner().getUUID())) return;
        if (p instanceof SmallRocketEntity) rocket = true;
        if (p instanceof Gb500Entity gb && gb.getGuideType() == 1) bomb = true;
    }

    static ServerPlayer player(GameTestHelper test) {
        var level = test.getLevel();
        var p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "PilotTest"));
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), p);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        p.setHealth(1000);
        p.setPos(Vec3.atBottomCenterOf(test.absolutePos(new BlockPos(11, 2, 11))));
        // Mock players don't keep a simulation-distance halo when the GameTest runner
        // moves between batches. Supply it in the fixture only and release on cleanup.
        var center = new ChunkPos(p.blockPosition());
        level.getChunkSource().addRegionTicket(TicketType.FORCED, center, 9, center);
        p.getPersistentData().putLong("TestCenter", center.toLong());
        level.addNewPlayer(p);
        for (int i = 0; i < 60; i++) p.tick();
        return p;
    }

    static void remove(ServerPlayer p) {
        var center = new ChunkPos(p.getPersistentData().getLong("TestCenter"));
        p.serverLevel().getChunkSource().removeRegionTicket(TicketType.FORCED, center, 9, center);
        p.stopRiding();
        p.serverLevel().removePlayerImmediately(p, Entity.RemovalReason.DISCARDED);
    }

    // These arenas extend beyond the template. Restore their blocks before another
    // batch measures surface height or checks sight across the same chunks.
    static class TestField {
        final GameTestHelper test;
        final ServerPlayer player;
        final BlockPos origin;
        private final Map<BlockPos, BlockState> before = new HashMap<>();

        TestField(GameTestHelper test, BlockPos start) {
            this.test = test;
            origin = test.absolutePos(start);
            player = AirRaidGameTests.player(test);
            player.setGameMode(GameType.SURVIVAL);
        }

        void set(BlockPos pos, BlockState state) {
            before.computeIfAbsent(pos.immutable(), test.getLevel()::getBlockState);
            test.getLevel().setBlock(pos, state, 2);
        }

        void fill(int x, int y, int z, int endX, int endY, int endZ, Block block) {
            for (var pos : BlockPos.betweenClosed(origin.offset(x, y, z), origin.offset(endX, endY, endZ)))
                set(pos, block.defaultBlockState());
        }

        void close() {
            remove(player);
            before.forEach((pos, state) -> test.getLevel().setBlock(pos, state, 2));
        }
    }

    // A region ticket alone doesn't mean the player and projectiles are indexed yet.
    // Start the encounter clock only once all entity sections along the shot are live.
    static void onLoadedRange(GameTestHelper test, BlockPos from, BlockPos to, Runnable cleanup,
                              Supplier<Runnable> encounter) {
        var first = new ChunkPos(from);
        var last = new ChunkPos(to);
        var level = test.getLevel();
        test.onEachTick(new Runnable() {
            int waiting;
            Runnable tick;

            @Override public void run() {
                if (tick != null) {
                    tick.run();
                    return;
                }
                if (ChunkPos.rangeClosed(first, last).allMatch(pos -> level.areEntitiesLoaded(pos.toLong())
                        && level.isPositionEntityTicking(pos.getMiddleBlockPosition(from.getY())))) {
                    tick = encounter.get();
                } else if (++waiting == 270) {
                    cleanup.run();
                    test.fail("Firing range entity sections did not load: " + first + " to " + last);
                }
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "ai_heli", timeoutTicks = 760)
    public static void hind(GameTestHelper test) { attack(test, "mi24v", false); }

    @GameTest(template = "dr_sbw_floor", batch = "ai_jet", timeoutTicks = 460)
    public static void fulcrum(GameTestHelper test) { attack(test, "mig29m", true); }

    @GameTest(template = "dr_sbw_floor", batch = "ai_lost", timeoutTicks = 320)
    public static void lostContact(GameTestHelper test) {
        var player = player(test);
        var state = new Object() { VehicleEntity plane; Entity pilot; int tick, start; };
        test.onEachTick(() -> {
            int t = ++state.tick;
            if (t < 30) return;
            if (state.plane == null) {
                state.plane = AirRaid.spawn(test.getLevel(), "mi24p", player);
                if (state.plane == null) return;
                state.pilot = state.plane.getActiveDriver();
                state.start = t;
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            }
            if (state.plane.isRemoved() || t - state.start >= 210) {
                remove(player);
                test.assertTrue(t - state.start >= 159 && state.plane.isRemoved() && state.pilot.isRemoved(),
                        "Pilot did not search and then leave after losing the only eligible target");
                test.succeed();
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "ai_function", timeoutTicks = 500)
    public static void airborneFunction(GameTestHelper test) {
        var p = player(test);
        var level = test.getLevel();
        var state = new Object() { Mig29mEntity plane; Vec3 start; int tick; };
        test.onEachTick(() -> {
            int t = ++state.tick;
            if (state.plane == null) {
                // Match the function's "execute if loaded" gate. At the edge of a fresh test
                // field the ticket may tick before the entity section has finished loading.
                if (t < 25) return;
                var pos = new ChunkPos(p.blockPosition().north(88));
                var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
                if (chunk == null || chunk.getFullStatus() != FullChunkStatus.ENTITY_TICKING
                        || !level.areEntitiesLoaded(pos.toLong())) return;
                var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(2)
                        .withPosition(p.position()).withSuppressedOutput();
                level.getServer().getCommands().performPrefixedCommand(source, "function dragonrise_reforge:spawn/mig29m_patrol");
                var jets = level.getEntitiesOfClass(Mig29mEntity.class, p.getBoundingBox().inflate(110));
                test.assertTrue(jets.size() == 1, "Function did not summon exactly one MiG");
                var v = state.plane = jets.get(0);
                state.start = v.position();
                test.assertTrue(v.getActiveDriver() instanceof TerroristEntity pilot && pilot.role == TerroristEntity.Role.PILOT
                        && v.getTags().contains("dr_air_raid") && v.getPower() > 0 && v.getGearUp()
                        && v.getEngineStartOver() && v.getDeltaMovement().z > 1.5 && v.getY() > p.getY() + 40,
                        "Missing airborne pilot, engine, speed or height");
                test.assertTrue("Pylon4".equals(v.getGunName(0)) && v.getGunData(0).selectedAmmoType.get() == 2
                        && v.getGunData(0).ammo.get() == 2, "Invalid GB-500s");
            }
            var jet = state.plane;
            if (jet.getZ() - state.start.z < 90 && !jet.isRemoved() && t < 470) return;
            test.assertTrue(jet.getY() > state.start.y - 18 && !jet.isRemoved() && jet.getDeltaMovement().z > 1
                    && jet.getGunData("Pylon4").ammo.get() == 1, "No sustained flight and bomb pass");
            AirRaid.dismiss(jet);
            remove(p);
            test.succeed();
        });
    }

    private static void attack(GameTestHelper test, String model, boolean jet) {
        // The adjacent stair trial extends a stone floor to within four blocks of
        // this player. Match its elevation so the approach ray cannot hit its underside.
        var field = new TestField(test, new BlockPos(11, 8, 11));
        field.fill(-7, -1, -7, 7, -1, 7, Blocks.STONE);
        var p = field.player;
        p.setPos(Vec3.atBottomCenterOf(field.origin));
        var state = new Object() { VehicleEntity plane; int tick; Vec3 start; };
        test.onEachTick(() -> {
            int t = state.tick++;
            if (t < 40) return;
            if (state.plane == null) {
                state.plane = AirRaid.spawn(test.getLevel(), model, p);
                if (state.plane == null) {
                    if (t > 135) {
                        field.close();
                        test.fail("Cannot spawn " + model);
                    }
                    return;
                }
                state.start = state.plane.position();
                var driver = state.plane.getActiveDriver();
                test.assertTrue(driver instanceof TerroristEntity npc && npc.role == TerroristEntity.Role.PILOT, "wrong pilot");
                owner = driver.getUUID();
                rocket = bomb = false;
            }
            var plane = state.plane;
            boolean success = (jet ? bomb : rocket) && p.getHealth() < 1000;
            if (success || t >= (jet ? 420 : 720) || plane.isRemoved()) {
                var driver = test.getLevel().getEntity(owner);
                owner = null;
                AirRaid.dismiss(plane);
                field.close();
                test.assertTrue(success, model + " did not hit (rocket=" + rocket + ", bomb=" + bomb
                        + ", tick=" + t + ", path=" + state.start + " -> " + plane.position() + ")");
                test.assertTrue(plane.distanceToSqr(state.start) > 1 && plane.isRemoved()
                        && (driver == null || driver.isRemoved()), "No flight or orphaned pilot");
                test.succeed();
            }
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "ai_steal", timeoutTicks = 540)
    public static void unattendedCar(GameTestHelper test) {
        var car = test.spawn(ModEntities.SANTANA.get(), 11, 2, 9);
        var start = car.position();
        car.setEnergy(car.getMaxEnergy());
        var first = test.spawn(ModEntities.TERRORIST_DRIVER.get(), 3, 2, 9);
        var second = test.spawn(ModEntities.TERRORIST_DRIVER.get(), 19, 2, 9);
        var p = player(test);
        test.assertTrue(car.boardSeat(p, 1), "No player passenger");
        test.runAfterDelay(35, () -> {
            test.assertTrue(car.getNthEntity(1) == p && car.getActiveDriver() == null, "Occupied car claimed");
            p.stopRiding();
            car.setLocked(true);
        });
        test.runAfterDelay(70, () -> {
            test.assertTrue(!car.isVehicle(), "Locked car claimed");
            car.setLocked(false);
            remove(p);
        });
        test.succeedWhen(() -> {
            test.assertTrue((car.getActiveDriver() == first || car.getActiveDriver() == second)
                    && car.getPassengers().size() == 1 && car.getNthEntity(0) == car.getActiveDriver(), "Driver failed to claim car");
            test.assertTrue(car.getEnergy() < car.getMaxEnergy() && car.position().subtract(start).horizontalDistance() > 1,
                    "Driver never drove");
            first.discard();
            second.discard();
            car.discard();
        });
    }
}
