package com.redabysslucia.dragonrise_reforge.spawner;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.CompoundTagArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.synchronization.SuggestionProviders;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class SpawnerCommands {
    private SpawnerCommands() {}

    public static void register(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(literal("event").then(argument("event", ResourceLocationArgument.id()).executes(c -> {
            var source = c.getSource();
            var event = ResourceLocationArgument.getId(c, "event");
            int count = ScriptSpawners.emit(source.getLevel(), event);
            if (count == 0) throw error("no_match", event);
            source.sendSuccess(() -> text("emitted", event, count), false);
            return count;
        })));
        var branch = literal("spawner");
        branch.then(literal("set").then(argument("pos", BlockPosArgument.blockPos())
                .then(argument("id", ResourceLocationArgument.id()).suggests(SuggestionProviders.SUMMONABLE_ENTITIES)
                        .executes(c -> configure(c, true, new CompoundTag()))
                        .then(argument("options", CompoundTagArgument.compoundTag()).executes(c ->
                                configure(c, true, CompoundTagArgument.getCompoundTag(c, "options")))))));
        branch.then(literal("config").then(argument("pos", BlockPosArgument.blockPos())
                .then(argument("options", CompoundTagArgument.compoundTag()).executes(c ->
                        configure(c, false, CompoundTagArgument.getCompoundTag(c, "options"))))));
        branch.then(literal("trigger").then(argument("pos", BlockPosArgument.blockPos()).executes(c -> {
            var block = block(c);
            int count = ScriptSpawners.trigger(c.getSource().getLevel(), block.getBlockPos());
            if (count == 0) throw error("status." + block.status());
            c.getSource().sendSuccess(() -> text("result", count, text("status." + block.status())), false);
            return count;
        })));
        branch.then(literal("get").then(argument("pos", BlockPosArgument.blockPos()).executes(c -> {
            var block = block(c);
            c.getSource().sendSuccess(() -> text("result", block.lastCount(), text("status." + block.status()))
                    .append(" ").append(block.config().toString()), false);
            return block.lastCount();
        })));
        root.then(branch);
    }

    private static ScriptSpawnerBlockEntity block(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        var pos = BlockPosArgument.getLoadedBlockPos(c, "pos");
        if (c.getSource().getLevel().getBlockEntity(pos) instanceof ScriptSpawnerBlockEntity spawner) return spawner;
        throw error("not_block");
    }

    private static int configure(CommandContext<CommandSourceStack> c, boolean replace, CompoundTag options)
            throws CommandSyntaxException {
        var block = block(c);
        var config = replace ? new CompoundTag() : block.config();
        for (String key : options.getAllKeys()) config.put(key, options.get(key).copy());
        if (replace) config.putString("Type", ResourceLocationArgument.getId(c, "id").toString());
        try {
            block.configure(c.getSource().getLevel(), config);
        } catch (IllegalArgumentException e) {
            throw error("invalid", e.getMessage());
        }
        c.getSource().sendSuccess(() -> text("saved", config.getString("Type")), false);
        return 1;
    }

    public static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return Component.translatable("spawner.dragonrise_reforge." + key, args);
    }

    private static CommandSyntaxException error(String key, Object... args) {
        return new SimpleCommandExceptionType(text(key, args)).create();
    }
}
