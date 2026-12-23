package com.redabysslucia.dragonrise_reforge.command;

import com.atsuishio.superbwarfare.entity.vehicle.base.VehicleEntity;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.AmmoSupplyStationEntity;
import com.redabysslucia.dragonrise_reforge.entities.AirRaid;
import com.redabysslucia.dragonrise_reforge.entities.ArmedNpc;
import com.redabysslucia.dragonrise_reforge.entities.BattleOrders;
import com.redabysslucia.dragonrise_reforge.events.BattleScores;
import com.redabysslucia.dragonrise_reforge.raid.VillageRaids;
import com.redabysslucia.dragonrise_reforge.sensor.SensorCommands;
import com.redabysslucia.dragonrise_reforge.spawner.SpawnerCommands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Predicate;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** Operators, command blocks and functions all use the same command source and selectors. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class BattleCommand {
    private static final List<String> SQUADS = List.of("infantry", "anti_tank", "peacekeepers_asia",
            "peacekeepers_africa", "peacekeepers_europe", "peacekeepers_armor");
    private static final List<String> VEHICLES = List.of("t55a_patrol", "ba10_patrol", "amx56_patrol",
            "leopard_1_patrol", "t72b3_patrol", "mig29m_patrol", "convoy", "reinforcements");
    private BattleCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var root = literal("dr").requires(source -> source.hasPermission(2));
        var ai = literal("ai");
        for (var mode : List.of("ceasefire", "resume", "hold", "aggressive"))
            ai.then(literal(mode).then(argument("units", EntityArgument.entities())
                    .executes(c -> order(c, mode, null, null, 0))));
        for (var mode : List.of("attack", "follow"))
            ai.then(literal(mode).then(argument("units", EntityArgument.entities())
                    .then(argument("target", EntityArgument.entity())
                            .executes(c -> order(c, mode, EntityArgument.getEntity(c, "target"), null, 0)))));
        ai.then(literal("defend").then(argument("units", EntityArgument.entities())
                .then(argument("pos", BlockPosArgument.blockPos())
                        .then(argument("radius", IntegerArgumentType.integer(1, 128))
                                .executes(c -> order(c, "defend", null, BlockPosArgument.getLoadedBlockPos(c, "pos"),
                                        IntegerArgumentType.getInteger(c, "radius")))))));
        root.then(ai);

        var vehicle = literal("vehicle");
        vehicle.then(literal("health").then(argument("unit", EntityArgument.entity())
                .executes(c -> report(c, "health", BattleScores.health(single(c))))));
        vehicle.then(literal("ammo").then(argument("unit", EntityArgument.entity())
                .executes(c -> ammo(c, 0))
                .then(argument("seat", IntegerArgumentType.integer(0))
                        .executes(c -> ammo(c, IntegerArgumentType.getInteger(c, "seat"))))));
        vehicle.then(literal("repair").then(argument("units", EntityArgument.entities())
                .executes(c -> vehicles(c, "repair", BattleCommand::repair))));
        vehicle.then(literal("resupply").then(argument("units", EntityArgument.entities())
                .executes(c -> vehicles(c, "resupply", AmmoSupplyStationEntity::resupply))));
        vehicle.then(literal("lock").then(argument("units", EntityArgument.entities())
                .then(argument("locked", BoolArgumentType.bool()).executes(c -> {
                    boolean locked = BoolArgumentType.getBool(c, "locked");
                    return vehicles(c, "lock", v -> {
                        if (v.getLocked() == locked) return false;
                        v.setLocked(locked);
                        return true;
                    });
                }))));
        var crew = argument("units", EntityArgument.entities());
        for (String faction : List.of("terrorist", "peacekeeper"))
            crew.then(literal(faction).executes(c -> vehicles(c, "crew",
                    v -> BattleOrders.crew(v, faction.equals("peacekeeper")))));
        vehicle.then(literal("crew").then(crew));
        root.then(vehicle);

        var spawn = literal("spawn");
        var air = literal("air");
        for (String model : List.of("mi24v", "mi24p", "mig29m"))
            air.then(literal(model).then(argument("target", EntityArgument.player()).executes(c -> {
                var plane = AirRaid.spawn(c.getSource().getLevel(), model, EntityArgument.getPlayer(c, "target"));
                if (plane == null) throw error("air");
                return report(c, model, 1);
            })));
        spawn.then(air);
        for (String kind : List.of("squad", "vehicle")) {
            var branch = literal(kind);
            for (String name : kind.equals("squad") ? SQUADS : VEHICLES)
                branch.then(literal(name).executes(c -> spawn(c, name, c.getSource().getPosition()))
                        .then(argument("pos", Vec3Argument.vec3()).executes(c ->
                                spawn(c, name, Vec3Argument.getVec3(c, "pos")))));
            spawn.then(branch);
        }
        root.then(spawn);
        root.then(literal("raid")
                .then(literal("start").then(argument("pos", BlockPosArgument.blockPos())
                        .then(argument("tier", IntegerArgumentType.integer(1, 3))
                                .executes(c -> raid(c, IntegerArgumentType.getInteger(c, "tier"))))))
                .then(literal("stop").then(argument("pos", BlockPosArgument.blockPos()).executes(c -> raid(c, 0)))));
        SpawnerCommands.register(root);
        SensorCommands.register(root);
        event.getDispatcher().register(root);
    }

    private static int raid(CommandContext<CommandSourceStack> c, int tier) throws CommandSyntaxException {
        if (!VillageRaids.command(c.getSource().getLevel(), BlockPosArgument.getLoadedBlockPos(c, "pos"), tier))
            throw error(tier == 0 ? "raid_stop" : "raid_start");
        return report(c, tier == 0 ? "raid stop" : "raid start", 1);
    }

    private static CommandSyntaxException error(String key) {
        return new SimpleCommandExceptionType(Component.translatable("commands.dragonrise_reforge." + key)).create();
    }

    private static int report(CommandContext<CommandSourceStack> c, String action, int result) {
        c.getSource().sendSuccess(() -> Component.translatable("commands.dragonrise_reforge.result", action, result), false);
        return result;
    }

    private static int spawn(CommandContext<CommandSourceStack> c, String preset, Vec3 pos) throws CommandSyntaxException {
        var source = c.getSource();
        var level = source.getLevel();
        var block = BlockPos.containing(pos);
        if (!level.isInWorldBounds(block) || !level.getWorldBorder().isWithinBounds(block) || !level.hasChunkAt(block))
            throw error("position");
        var functions = source.getServer().getFunctions();
        var id = ResourceLocation.fromNamespaceAndPath(Dragonrise_reforge.MODID, "spawn/" + preset);
        var function = functions.get(id).orElseThrow(() -> error("preset"));
        // Use the same datapack function as /function. Never elevate the caller's permissions.
        return functions.execute(function, source.withPosition(pos).withSuppressedOutput().withMaximumPermission(2));
    }

    private static int order(CommandContext<CommandSourceStack> c, String mode, Entity target,
                             BlockPos pos, int radius) throws CommandSyntaxException {
        var units = new LinkedHashSet<PathfinderMob>();
        for (var entity : EntityArgument.getEntities(c, "units")) {
            if (entity instanceof ArmedNpc npc) units.add(npc.combat().mob);
            if (entity instanceof VehicleEntity car)
                for (var rider : car.getPassengers()) if (rider instanceof ArmedNpc npc) units.add(npc.combat().mob);
        }
        if ("attack".equals(mode) && target instanceof VehicleEntity vehicle) {
            target = vehicle.getActiveDriver();
            if (target == null) throw error("target");
        }
        int count = 0;
        for (var mob : units)
            if (mob.isAlive() && BattleOrders.issue(mob, mode, target, pos, radius)) count++;
        if (count == 0) throw error("target");
        return report(c, mode, count);
    }

    private static VehicleEntity single(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        if (EntityArgument.getEntity(c, "unit") instanceof VehicleEntity v) return v;
        throw error("vehicle");
    }

    private static int ammo(CommandContext<CommandSourceStack> c, int seat) throws CommandSyntaxException {
        var v = single(c);
        if (seat >= v.getMaxPassengers()) throw error("seat");
        return report(c, "ammo", v.getAmmoCount(seat));
    }

    private static int vehicles(CommandContext<CommandSourceStack> c, String name, Predicate<VehicleEntity> apply)
            throws CommandSyntaxException {
        int eligible = 0, count = 0;
        for (var entity : EntityArgument.getEntities(c, "units")) {
            if (!(entity instanceof VehicleEntity v) || v.isWreck() || !v.isAlive() || v.getHealth() <= 0) continue;
            eligible++;
            if (apply.test(v)) count++;
        }
        if (eligible == 0) throw error("vehicle");
        if ("crew".equals(name) && count == 0) throw error("crew");
        return report(c, name, count);
    }

    private static boolean repair(VehicleEntity v) {
        boolean changed = v.getHealth() < v.getMaxHealth()
                || v.getLeftWheelHealth() < v.getLeftWheelMaxHealth() || v.getRightWheelHealth() < v.getRightWheelMaxHealth()
                || v.getMainEngineHealth() < v.getMainEngineMaxHealth() || v.getSubEngineHealth() < v.getSubEngineMaxHealth();
        changed |= v.getLeftWheelDamaged() || v.getRightWheelDamaged() || v.getMainEngineDamaged() || v.getSubEngineDamaged();
        v.setHealth(v.getMaxHealth());
        v.setLeftWheelHealth(v.getLeftWheelMaxHealth());
        v.setRightWheelHealth(v.getRightWheelMaxHealth());
        v.setMainEngineHealth(v.getMainEngineMaxHealth());
        v.setSubEngineHealth(v.getSubEngineMaxHealth());
        v.setLeftWheelDamaged(false);
        v.setRightWheelDamaged(false);
        v.setMainEngineDamaged(false);
        v.setSubEngineDamaged(false);
        for (var turret : v.getTurrets()) {
            changed |= turret.getHealth() < turret.getMaxHealth() || turret.getDamaged() || turret.getBurned();
            turret.setHealth(turret.getMaxHealth());
            turret.setDamaged(false);
            turret.setBurned(false);
            turret.setBurnTimer(0);
        }
        return changed;
    }
}
