package com.redabysslucia.dragonrise_reforge.spawner;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.authlib.GameProfile;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.init.ModBlocks;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder(Dragonrise_reforge.MODID)
@PrefixGameTestTemplate(false)
public final class ScriptSpawnerGameTests {
    private static final BlockPos BASE = new BlockPos(10, 3, 10);
    private static final String HERE = "~ ~ ~";
    private static final String SET = "dr spawner set " + HERE + " ";
    private static final String CONFIG = "dr spawner config " + HERE + " ";
    private static final String FIRE = "dr spawner trigger " + HERE;

    private static int command(GameTestHelper test, String line, int permission) {
        var level = test.getLevel();
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(permission)
                .withPosition(test.absolutePos(BASE).getCenter()).withSuppressedOutput();
        return level.getServer().getCommands().performPrefixedCommand(source, line);
    }

    private static void check(GameTestHelper test, String line, int expected) {
        int actual = command(test, line, 2);
        var be = test.getLevel().getBlockEntity(test.absolutePos(BASE));
        test.assertTrue(actual == expected, line + " expected " + expected + ", got " + actual
                + " status " + (be instanceof ScriptSpawnerBlockEntity b ? b.status() : "removed"));
    }

    private static ScriptSpawnerBlockEntity place(GameTestHelper test, boolean vehicle) {
        test.setBlock(BASE, (vehicle ? ModBlocks.SCRIPT_VEHICLE_SPAWNER : ModBlocks.SCRIPT_ENTITY_SPAWNER).get());
        return (ScriptSpawnerBlockEntity)test.getLevel().getBlockEntity(test.absolutePos(BASE));
    }

    private static List<Entity> tagged(GameTestHelper test, String tag) {
        return test.getLevel().getEntities((Entity)null, new AABB(test.absolutePos(BASE)).inflate(10),
                e -> e.getTags().contains(tag) && e.isAlive());
    }

    private static void clear(GameTestHelper test, String tag) {
        for (var e : tagged(test, tag)) {
            for (var rider : e.getPassengers()) rider.discard();
            e.discard();
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "script_redstone", setupTicks = 12)
    public static void spawnerEdges(GameTestHelper test) {
        var block = place(test, false);
        check(test, SET + "minecraft:pig {Cooldown:2,Tag:\"pulse_pig\",Count:2}", 1);
        var wire = BASE.west();
        test.setBlock(wire, Blocks.REDSTONE_BLOCK);
        test.assertTrue(tagged(test, "pulse_pig").size() == 2, "First pulse " + block.status());
        check(test, FIRE, 0);
        test.runAfterDelay(4, () -> {
            test.setBlock(BASE.east(), Blocks.REDSTONE_BLOCK);
            test.assertTrue(tagged(test, "pulse_pig").size() == 2, "Repeated while powered");
            test.setBlock(BASE.east(), Blocks.AIR);
            test.setBlock(wire, Blocks.AIR);
            clear(test, "pulse_pig");
            test.setBlock(wire, Blocks.REDSTONE_BLOCK);
            test.assertTrue(tagged(test, "pulse_pig").size() == 2, "Second pulse missed");
            clear(test, "pulse_pig");
            test.setBlock(wire, Blocks.AIR);
            check(test, CONFIG + "{Redstone:0b}", 1);
        });
        test.runAfterDelay(9, () -> {
            test.setBlock(wire, Blocks.REDSTONE_BLOCK);
            test.assertTrue(tagged(test, "pulse_pig").isEmpty(), "Disabled input fired");
            check(test, FIRE, 2);
            clear(test, "pulse_pig");
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "script_checkpoint", setupTicks = 12)
    public static void spawnerCheckpoint(GameTestHelper test) {
        place(test, false);
        test.setBlock(BASE.east(7), ModBlocks.SCRIPT_VEHICLE_SPAWNER.get());
        check(test, "dr spawner set ~7 ~ ~ dragonrise_reforge:t55a {Event:\"bridge:backup\",Crew:\"terrorist\","
                + "Tag:\"dr_watch.convoy\",Redstone:0b,Data:{Tags:[\"dr_mission\"]}}", 1);
        check(test, SET + "dragonrise_reforge:terrorist_sniper {Event:\"bridge:start\",OnDeath:\"bridge:backup\","
                + "Tag:\"dr_mission\",Data:{Tags:[\"dr_hold\"]}}", 1);
        check(test, "dr event bridge:start", 1);
        var guard = tagged(test, "dr_hold").get(0);
        test.assertTrue(guard.getTags().contains("dr_mission"), "Extra tag lost");
        guard.kill();
        var trucks = tagged(test, "dr_watch.convoy");
        test.assertTrue(trucks.size() == 1 && trucks.get(0).getPassengers().size() == 2
                && trucks.get(0).getTags().contains("dr_mission"), "Checkpoint reinforcements failed");
        clear(test, "dr_watch.convoy");
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "script_event", setupTicks = 12)
    public static void spawnerBindings(GameTestHelper test) {
        var block = place(test, false);
        test.setBlock(BASE.east(5), ModBlocks.SCRIPT_ENTITY_SPAWNER.get());
        check(test, SET + "minecraft:pig {Event:\"demo:start\",Tag:\"first_wave\",Cooldown:2}", 1);
        check(test, "dr spawner set ~5 ~ ~ minecraft:pig {Event:\"demo:start\",Tag:\"first_wave\"}", 1);
        check(test, "dr event demo:start", 2);
        var saved = block.saveWithFullMetadata();
        block.load(saved);
        check(test, "dr event demo:start", 0);
        test.assertTrue(tagged(test, "first_wave").size() == 2 && block.config().getInt("Cooldown") == 2, "Save lost configuration");
        clear(test, "first_wave");
        test.setBlock(BASE.east(5), Blocks.AIR);
        test.runAfterDelay(4, () -> {
            check(test, "dr event demo:start", 1);
            clear(test, "first_wave");
            check(test, CONFIG + "{Event:\"demo:second\"}", 1);
        });
        test.runAfterDelay(8, () -> {
            check(test, "dr event demo:start", 0);
            check(test, "dr event demo:second", 1);
            clear(test, "first_wave");
            test.setBlock(BASE, Blocks.AIR);
            check(test, "dr event demo:second", 0);
            test.succeed();
        });
    }

    @GameTest(template = "dr_sbw_floor", batch = "script_mission", setupTicks = 12)
    public static void spawnerDeathChain(GameTestHelper test) {
        place(test, false);
        test.setBlock(BASE.east(6), ModBlocks.SCRIPT_VEHICLE_SPAWNER.get());
        check(test, "team add script_red", 1);
        check(test, SET + "minecraft:zombie {Team:\"script_red\",Tag:\"script_boss\",OnDeath:\"demo:backup\","
                + "OnSpawn:\"dragonrise_reforge:test/script_spawner\",Data:{NoAI:1b}}", 1);
        check(test, "dr spawner set ~6 ~ ~ dragonrise_reforge:t55a {Event:\"demo:backup\",Y:3,"
                + "Tag:\"script_car\",Crew:\"terrorist\",OnDeath:\"demo:clear\"}", 1);
        check(test, FIRE, 1);
        var z = (Zombie)tagged(test, "script_boss").get(0);
        test.assertTrue(z.isNoAi() && z.getTeam() != null && z.getTags().contains("dr_test_callback")
                && z.getTags().contains("dr_test_position"), "Function context, team or NBT missing");
        test.setBlock(BASE.west(5), ModBlocks.SCRIPT_ENTITY_SPAWNER.get());
        check(test, "dr spawner set ~-5 ~ ~ minecraft:pig {Event:\"demo:clear\",Tag:\"rescued\"}", 1);
        var exit = (ScriptSpawnerBlockEntity)test.getLevel().getBlockEntity(test.absolutePos(BASE.west(5)));
        z.kill();
        var vehicles = tagged(test, "script_car");
        test.assertTrue(vehicles.size() == 1, "Death did not dispatch vehicle event");
        var tank = (VehicleEntity)vehicles.get(0);
        test.assertTrue(tank.getPassengers().size() == 2 && tank.getEnergy() > 0, "Missing crew or energy");
        tank.addTag("dr_no_drop");
        tank.onHurt(tank.getMaxHealth() + 1, z, true);
        test.runAfterDelay(2, () -> test.assertTrue(tagged(test, "rescued").isEmpty(), "Spawned in the blast"));
        test.runAfterDelay(10, () -> {
            test.assertTrue(exit.lastCount() == 1 && tagged(test, "rescued").size() == 1,
                    "Vehicle event status=" + exit.status() + " count=" + exit.lastCount() + " hp=" + tank.getHealth()
                    + " tick=" + tank.tickCount + " wreck=" + tank.isWreck() + " tags=" + tank.getTags());
            clear(test, "rescued");
            for (var rider : tank.getPassengers()) rider.discard();
            tank.discard();
            command(test, "team remove script_red", 2);
            test.succeed();
        });
    }

    public static final class Observer {
        final ScriptSpawnerBlockEntity watched;
        boolean cancel = true;
        int before, after, recursive;

        Observer(ScriptSpawnerBlockEntity watched) { this.watched = watched; }

        @SubscribeEvent public void before(ScriptSpawnerEvent.Before event) {
            if (event.spawner != watched) return;
            before++;
            if (cancel) event.setCanceled(true);
        }

        @SubscribeEvent public void spawned(ScriptSpawnerEvent.Spawned event) {
            if (event.spawner != watched) return;
            after++;
            event.entity.addTag("hook_observed");
            recursive += ScriptSpawners.trigger(event.level, watched.getBlockPos());
        }
    }

    @GameTest(template = "dr_sbw_floor", batch = "script_editor", setupTicks = 12)
    public static void spawnerEditorAndHooks(GameTestHelper test) {
        var block = place(test, false);
        var level = test.getLevel();
        var pos = block.getBlockPos();
        var editor = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "MapEditor")) {
            @Override public boolean canUseGameMasterBlocks() { return true; }
            @Override public void displayClientMessage(Component msg, boolean overlay) {}
        };
        var cfg = block.config();
        cfg.putString("Type", "minecraft:pig");
        cfg.putString("Event", "test:hook");
        var dimension = level.dimension().location();
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var save = new SpawnerPackets.Save(dimension, pos, false, cfg);
            SpawnerPackets.Save.write(save, buffer);
            var decoded = SpawnerPackets.Save.read(buffer);
            editor.setPos(pos.getCenter().add(12, 0, 0));
            test.assertTrue(!decoded.apply(editor), "Remote editor could write");
            editor.setPos(pos.getCenter());
            test.assertTrue(!new SpawnerPackets.Save(dimension, pos, true, cfg).apply(editor), "Wrong block type");
            test.assertTrue(decoded.apply(editor), "Valid edit rejected");
            var opened = new SpawnerPackets.Open(dimension, pos, false, block.config(), block.status(), 0, false);
            SpawnerPackets.Open.write(opened, buffer);
            test.assertTrue(SpawnerPackets.Open.read(buffer).equals(opened), "Editor lost configuration");
        } finally {
            buffer.release();
        }
        var observer = new Observer(block);
        MinecraftForge.EVENT_BUS.register(observer);
        try {
            check(test, "dr event test:hook", 0);
            test.assertTrue(block.status().equals("cancelled") && observer.after == 0, "Ignored cancellation");
            observer.cancel = false;
            check(test, "dr event test:hook", 1);
            test.assertTrue(observer.before == 2 && observer.after == 1 && observer.recursive == 0
                    && tagged(test, "hook_observed").size() == 1, "Hook count or recursion guard");
            clear(test, "hook_observed");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(observer);
        }
        test.succeed();
    }

    @GameTest(template = "dr_sbw_floor", batch = "script_validation", setupTicks = 12)
    public static void spawnerValidation(GameTestHelper test) {
        var block = place(test, false);
        var level = test.getLevel();
        var pos = block.getBlockPos();
        check(test, FIRE, 0);
        check(test, SET + "minecraft:pig {Tag:\"valid_spawn\",Event:\"demo:valid\"}", 1);
        test.assertTrue(command(test, FIRE, 0) == 0 && command(test, "dr event demo:valid", 0) == 0, "Non-OP triggered");
        var player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "MapVisitor"));
        player.setPos(pos.getCenter());
        test.assertTrue(!new SpawnerPackets.Save(level.dimension().location(), pos, false, block.config()).apply(player),
                "Non-OP edited settings");
        check(test, SET + "dragonrise_reforge:t55a", 0);
        check(test, CONFIG + "{Count:17}", 0);
        check(test, CONFIG + "{Data:{Pos:[0d,0d,0d]}}", 0);
        check(test, CONFIG + "{Event:\"not valid\"}", 0);
        check(test, CONFIG + "{X:65}", 0);
        check(test, CONFIG + "{OnSpawn:\"demo:missing\"}", 1);
        check(test, FIRE, 0);
        check(test, CONFIG + "{OnSpawn:\"\",Enabled:0b}", 1);
        check(test, FIRE, 0);
        check(test, CONFIG + "{Enabled:1b}", 1);
        test.setBlock(BASE.above(), Blocks.STONE);
        check(test, FIRE, 0);
        test.setBlock(BASE.above(), Blocks.AIR);
        test.assertTrue(ScriptSpawners.emit(level, ResourceLocation.tryParse("demo:valid")) == 1
                && tagged(test, "valid_spawn").size() == 1, "Validation damaged original binding");
        clear(test, "valid_spawn");
        place(test, true);
        check(test, SET + "minecraft:zombie", 0);
        check(test, SET + "dragonrise_reforge:ba10 {Crew:\"peacekeeper\"}", 0);
        check(test, SET + "dragonrise_reforge:ba10 {Tag:\"trial_car\"}", 1);
        test.assertTrue(ScriptSpawners.trigger(level, pos) == 1, "Direct vehicle API failed");
        clear(test, "trial_car");
        test.succeed();
    }
}
