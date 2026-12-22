package com.redabysslucia.dragonrise_reforge.sensor;

import com.mojang.authlib.GameProfile;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModBlocks;
import com.redabysslucia.dragonrise_reforge.init.ModEntities;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class EntitySensorGameTests {
    private static final BlockPos BASE = new BlockPos(10, 3, 10);
    private static final String CONFIG = "dr sensor config ~ ~ ~ ";
    private static final String GET = "dr sensor get ~ ~ ~";

    private static int run(GameTestHelper test, String command, int permission) {
        var level = test.getLevel();
        var source = level.getServer().createCommandSourceStack().withLevel(level)
                .withPermission(permission).withPosition(test.absolutePos(BASE).getCenter()).withSuppressedOutput();
        return level.getServer().getCommands().performPrefixedCommand(source, command);
    }

    private static void check(GameTestHelper test, String command, int expected) {
        int result = run(test, command, 2);
        test.assertTrue(result == expected, command + " returned " + result + ", expected " + expected);
    }

    private static EntitySensorBlockEntity place(GameTestHelper test, String config) {
        test.setBlock(BASE, ModBlocks.ENTITY_SENSOR.get());
        // Deliberately reversed, inclusive corners.
        check(test, "dr sensor area ~ ~ ~ ~2 ~3 ~-3 ~-2 ~ ~-6", 1);
        check(test, CONFIG + config, 1);
        return (EntitySensorBlockEntity)test.getLevel().getBlockEntity(test.absolutePos(BASE));
    }

    private static Pig pig(GameTestHelper test, int x, int z) {
        var pig = test.spawn(EntityType.PIG, x, 4, z);
        pig.setNoAi(true);
        pig.setNoGravity(true);
        pig.addTag("tripwire");
        return pig;
    }

    private static void move(GameTestHelper test, Entity e, int x, int z) {
        e.setPos(test.absolutePos(new BlockPos(x, 4, z)).getCenter());
    }

    private static void signal(GameTestHelper test, int expected) {
        int actual = test.getLevel().getSignal(test.absolutePos(BASE), Direction.EAST);
        test.assertTrue(actual == expected, "Expected signal " + expected + " got " + actual);
    }

    private static List<Entity> tagged(GameTestHelper test, String tag) {
        return test.getLevel().getEntities((Entity)null, new AABB(test.absolutePos(BASE)).inflate(11),
                e -> e.getTags().contains(tag) && e.isAlive());
    }

    @GameTest(template = "dr_sbw_floor", batch = "sensor_ambush", setupTicks = 12)
    public static void sensorAmbush(GameTestHelper test) {
        test.setBlock(BASE.east(), ModBlocks.SCRIPT_ENTITY_SPAWNER.get());
        test.setBlock(BASE.west(5), ModBlocks.SCRIPT_ENTITY_SPAWNER.get());
        test.setBlock(BASE.east(6), ModBlocks.SCRIPT_VEHICLE_SPAWNER.get());
        check(test, "dr spawner set ~1 ~ ~ minecraft:pig {Tag:\"wired\",Z:4,Cooldown:1}", 1);
        check(test, "dr spawner set ~-5 ~ ~ dragonrise_reforge:terrorist {Event:\"gate:foot\",Tag:\"ambush\","
                + "Cooldown:1,Data:{Tags:[\"dr_hold\",\"dr_passive\"]}}", 1);
        check(test, "dr spawner set ~6 ~ ~ dragonrise_reforge:t55a {Event:\"gate:armor\",Tag:\"escape_car\",Y:3}", 1);
        place(test, "{Filter:\"minecraft:pig\",Tag:\"tripwire\",Interval:1,OnEnter:\"gate:foot\",OnLeave:\"gate:armor\","
                + "EnterFunction:\"dragonrise_reforge:test/sensor_enter\",LeaveFunction:\"dragonrise_reforge:test/sensor_leave\"}");
        var first = pig(test, 4, 4);
        var second = pig(test, 16, 7);
        test.runAfterDelay(5, () -> {
            signal(test, 0);
            check(test, GET, 0);
            move(test, first, 8, 4);
        });
        test.runAfterDelay(10, () -> {
            signal(test, 15);
            check(test, GET, 1);
            test.assertTrue(tagged(test, "wired").size() == 1 && tagged(test, "ambush").size() == 1,
                    "Signal or entry missed the spawner");
            test.assertTrue(first.getTags().contains("test_entry") && first.getTags().contains("test_source"),
                    "Function lost the triggering entity or sensor position");
            move(test, second, 12, 7);
        });
        test.runAfterDelay(15, () -> {
            check(test, GET, 2);
            move(test, first, 4, 4);
        });
        test.runAfterDelay(20, () -> {
            signal(test, 15);
            check(test, GET, 1);
            test.assertTrue(tagged(test, "escape_car").isEmpty() && !second.getTags().contains("test_entry"),
                    "Group edge fired for an intermediate crossing");
            move(test, second, 16, 7);
        });
        test.runAfterDelay(25, () -> {
            signal(test, 0);
            check(test, GET, 0);
            test.assertTrue(tagged(test, "ambush").size() == 1 && tagged(test, "wired").size() == 1,
                    "Occupied area repeated activation");
            test.assertTrue(tagged(test, "escape_car").size() == 1 && second.getTags().contains("test_exit"),
                    "Missing last departure or vehicle");
            for (String tag : List.of("wired", "ambush", "escape_car", "tripwire"))
                tagged(test, tag).forEach(Entity::discard);
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "sensor_once", setupTicks = 12)
    public static void sensorOnceAndPersistence(GameTestHelper test) {
        var sensor = place(test, "{Mode:\"once\",Output:\"leave\",Pulse:3,Interval:1,Filter:\"minecraft:pig\"}");
        var pig = pig(test, 9, 5);
        test.runAfterDelay(6, () -> {
            signal(test, 0);
            check(test, GET, 1);
            sensor.load(sensor.saveWithFullMetadata());
            test.assertTrue(sensor.count() == 1, "Reload forgot occupancy");
            move(test, pig, 4, 4);
        });
        test.runAfterDelay(8, () -> {
            signal(test, 15);
            test.assertTrue(sensor.spent(), "Did not disarm");
            sensor.load(sensor.saveWithFullMetadata());
            move(test, pig, 9, 5);
        });
        test.runAfterDelay(13, () -> {
            signal(test, 0);
            check(test, GET, 0);
            test.assertTrue(sensor.spent(), "Rearmed on load");
            check(test, "dr sensor reset ~ ~ ~", 1);
        });
        test.runAfterDelay(17, () -> {
            check(test, GET, 1);
            check(test, CONFIG + "{Output:\"presence\"}", 1);
            signal(test, 15);
            check(test, CONFIG + "{Enabled:0b}", 1);
            signal(test, 0);
            check(test, GET, 0);
            pig.discard();
            test.succeed();
        });
    }

    public static final class Watch {
        final List<EntitySensorEvent> events = new ArrayList<>();
        final EntitySensorBlockEntity sensor;
        Watch(EntitySensorBlockEntity sensor) { this.sensor = sensor; }
        @SubscribeEvent public void record(EntitySensorEvent event) {
            if (event.sensor == sensor) events.add(event);
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "sensor_each", setupTicks = 12)
    public static void sensorEachAndFilters(GameTestHelper test) {
        var sensor = place(test, "{Mode:\"each\",Output:\"both\",Filter:\"living\",Tag:\"tripwire\",Team:\"sensor_red\","
                + "Interval:1,Pulse:2,OnEnter:\"gate:one\",OnLeave:\"gate:gone\"}");
        var a = pig(test, 9, 5);
        var b = pig(test, 4, 4);
        var ignored = pig(test, 12, 7);
        ignored.removeTag("tripwire");
        var watch = new Watch(sensor);
        MinecraftForge.EVENT_BUS.register(watch);
        run(test, "team add sensor_red", 2);
        run(test, "team join sensor_red @e[tag=tripwire,distance=..10]", 2);
        test.runAfterDelay(6, () -> {
            check(test, GET, 1);
            signal(test, 0);
            sensor.load(sensor.saveWithFullMetadata());
        });
        test.runAfterDelay(9, () -> {
            move(test, a, 4, 4);
            move(test, b, 9, 5);
        });
        test.runAfterDelay(10, () -> signal(test, 15));
        test.runAfterDelay(14, () -> {
            signal(test, 0);
            check(test, GET, 1);
            b.discard();
        });
        test.runAfterDelay(19, () -> {
            MinecraftForge.EVENT_BUS.unregister(watch);
            check(test, GET, 0);
            var log = watch.events;
            test.assertTrue(log.size() == 4 && log.get(0).entering && !log.get(1).entering
                    && log.get(1).entityId.equals(a.getUUID()) && log.get(2).entityId.equals(b.getUUID())
                    && log.get(2).entering && !log.get(3).entering && log.get(3).entityId.equals(b.getUUID())
                    && log.get(3).count == 0 && "gate:gone".equals(String.valueOf(log.get(3).eventId)),
                    "Wrong edges for identity swap, reload or removal: " + log.size());
            a.discard();
            ignored.discard();
            run(test, "team remove sensor_red", 2);
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "sensor_player", setupTicks = 12)
    public static void sensorPlayers(GameTestHelper test) {
        var level = test.getLevel();
        var sensor = place(test, "{Interval:1,Output:\"off\"}");
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Scout"));
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), player);
        player.setNoGravity(true);
        move(test, player, 10, 6);
        level.addNewPlayer(player);
        var teammate = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "ScoutTwo"));
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), teammate);
        teammate.setNoGravity(true);
        move(test, teammate, 8, 5);
        level.addNewPlayer(teammate);
        var npc = test.spawn(ModEntities.TERRORIST.get(), 11, 4, 6);
        npc.setNoAi(true);
        npc.setNoGravity(true);
        var visitor = new SensorPackets.Save(level.dimension().location(), sensor.getBlockPos(), sensor.config().save(), true);
        test.assertTrue(!visitor.apply(player), "Visitor edited the sensor");
        test.runAfterDelay(6, () -> {
            check(test, GET, 2);
            signal(test, 0);
            player.setGameMode(GameType.SPECTATOR);
        });
        test.runAfterDelay(8, () -> {
            check(test, GET, 1);
            move(test, teammate, 14, 5);
        });
        test.runAfterDelay(10, () -> {
            check(test, GET, 0);
            player.setGameMode(GameType.CREATIVE);
            check(test, CONFIG + "{Filter:\"survival\"}", 1);
        });
        test.runAfterDelay(14, () -> {
            check(test, GET, 0);
            check(test, CONFIG + "{Filter:\"npc\"}", 1);
        });
        test.runAfterDelay(18, () -> {
            try {
                check(test, GET, 1);
            } finally {
                level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                level.removePlayerImmediately(teammate, Entity.RemovalReason.DISCARDED);
                npc.discard();
            }
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "sensor_vehicle", setupTicks = 12)
    public static void sensorVehicle(GameTestHelper test) {
        place(test, "{Interval:1,Filter:\"vehicle\",Output:\"enter\",Pulse:3}");
        var vehicle = test.spawn(ModEntities.T55A.get(), 10, 4, 6);
        vehicle.addTag("dr_no_drop");
        test.runAfterDelay(2, () -> {
            check(test, GET, 1);
            signal(test, 15);
        });
        test.runAfterDelay(7, () -> {
            check(test, GET, 1);
            signal(test, 0);
            vehicle.onHurt(vehicle.getMaxHealth() + 1, null, true);
        });
        test.runAfterDelay(15, () -> {
            check(test, GET, 0);
            signal(test, 0);
            vehicle.discard();
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "sensor_editor", setupTicks = 12)
    public static void sensorEditor(GameTestHelper test) {
        var sensor = place(test, "{OnEnter:\"demo:entry\"}");
        var level = test.getLevel();
        var pos = sensor.getBlockPos();
        var dimension = level.dimension().location();
        var config = sensor.config();
        test.assertTrue(run(test, CONFIG + "{Enabled:0b}", 0) == 0, "Unprivileged config");
        for (String bad : List.of("Interval:0", "X1:257", "Pulse:-2", "Mode:\"oops\"", "Output:\"bad\"",
                "Filter:\"demo:missing\"", "OnEnter:\"bad id\"", "Typo:1")) check(test, CONFIG + "{" + bad + "}", 0);
        check(test, "dr sensor area ~ ~ ~ ~-200 ~-100 ~-200 ~200 ~100 ~200", 0);
        test.assertTrue(config.equals(sensor.config()), "Invalid edit changed sensor");
        var editor = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "SensorEditor")) {
            @Override public boolean canUseGameMasterBlocks() { return true; }
            @Override public void displayClientMessage(Component msg, boolean overlay) {}
        };
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var open = new SensorPackets.Open(dimension, pos, config.save(), 3, false, "");
            SensorPackets.Open.write(open, buffer);
            var edit = SensorPackets.Open.read(buffer);
            test.assertTrue(edit.equals(open), "Lost editor configuration");
            edit.config().putString("OnLeave", "demo:exit");
            SensorPackets.Save.write(new SensorPackets.Save(dimension, pos, edit.config(), true), buffer);
            var save = SensorPackets.Save.read(buffer);
            editor.setPos(pos.getCenter().add(10, 0, 0));
            test.assertTrue(!save.apply(editor), "Remote edit accepted");
            editor.setPos(pos.getCenter());
            test.assertTrue(save.apply(editor) && "demo:exit".equals(sensor.config().onLeave().toString()),
                    "Valid editor packet not applied");
        } finally {
            buffer.release();
        }
        test.succeed();
    }
}
