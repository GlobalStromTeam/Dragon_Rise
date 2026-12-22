package com.redabysslucia.dragonrise_reforge.sensor;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.CompoundTagArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class SensorCommands {
    private SensorCommands() {}

    public static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        var branch = literal("sensor");
        branch.then(literal("area").then(argument("pos", BlockPosArgument.blockPos())
                .then(argument("from", BlockPosArgument.blockPos()).then(argument("to", BlockPosArgument.blockPos())
                        .executes(c -> {
                            var sensor = block(c);
                            var options = new CompoundTag();
                            SensorConfig.putCorner(options, 1, BlockPosArgument.getBlockPos(c, "from").subtract(sensor.getBlockPos()));
                            SensorConfig.putCorner(options, 2, BlockPosArgument.getBlockPos(c, "to").subtract(sensor.getBlockPos()));
                            return configure(c, sensor, options);
                        })))));
        branch.then(literal("config").then(argument("pos", BlockPosArgument.blockPos())
                .then(argument("options", CompoundTagArgument.compoundTag()).executes(c ->
                        configure(c, block(c), CompoundTagArgument.getCompoundTag(c, "options"))))));
        branch.then(literal("get").then(argument("pos", BlockPosArgument.blockPos()).executes(c -> {
            var sensor = block(c);
            c.getSource().sendSuccess(() -> Component.literal("").append(status(sensor.count(), sensor.spent(),
                    sensor.config().enabled())).append(" ").append(sensor.config().save().toString()), false);
            return sensor.count();
        })));
        branch.then(literal("reset").then(argument("pos", BlockPosArgument.blockPos()).executes(c -> {
            block(c).reset();
            c.getSource().sendSuccess(() -> text("reset"), false);
            return 1;
        })));
        root.then(branch);
    }

    private static EntitySensorBlockEntity block(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
        if (c.getSource().getLevel().getBlockEntity(pos) instanceof EntitySensorBlockEntity sensor) return sensor;
        throw new SimpleCommandExceptionType(text("missing")).create();
    }

    private static int configure(CommandContext<CommandSourceStack> c, EntitySensorBlockEntity sensor, CompoundTag options)
            throws CommandSyntaxException {
        var data = sensor.config().save();
        try {
            sensor.configure(SensorConfig.parse(data.merge(options)));
        } catch (IllegalArgumentException e) {
            throw new SimpleCommandExceptionType(text("invalid", e.getMessage())).create();
        }
        c.getSource().sendSuccess(() -> text("saved"), false);
        return 1;
    }

    public static MutableComponent text(String key, Object... args) {
        return Component.translatable("sensor.dragonrise_reforge." + key, args);
    }

    public static Component status(int count, boolean spent, boolean enabled) {
        return text(!enabled ? "disabled" : spent ? "spent" : "count", count);
    }
}
