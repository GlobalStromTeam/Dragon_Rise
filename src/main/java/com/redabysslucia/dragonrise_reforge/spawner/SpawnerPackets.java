package com.redabysslucia.dragonrise_reforge.spawner;

import com.redabysslucia.dragonrise_reforge.client.ScriptSpawnerScreen;
import com.redabysslucia.dragonrise_reforge.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

public final class SpawnerPackets {
    private SpawnerPackets() {}

    public static void register() {
        ModNetwork.playToClient(Open.class, Open::write, Open::read, Open::handle);
        ModNetwork.playToServer(Save.class, Save::write, Save::read, Save::handle);
    }

    static void open(ServerPlayer editor, ScriptSpawnerBlockEntity block, Save failed) {
        var message = new Open(editor.level().dimension().location(), block.getBlockPos(), block.vehicle(),
                failed == null ? block.config() : failed.config, block.status(), block.lastCount(), failed != null);
        ModNetwork.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> editor), message);
    }

    public record Open(ResourceLocation dimension, BlockPos pos, boolean vehicle, CompoundTag config,
                       String status, int count, boolean rejected) {
        static void write(Open msg, FriendlyByteBuf buf) {
            buf.writeResourceLocation(msg.dimension).writeBlockPos(msg.pos).writeBoolean(msg.vehicle);
            buf.writeNbt(msg.config).writeUtf(msg.status).writeVarInt(msg.count).writeBoolean(msg.rejected);
        }

        static Open read(FriendlyByteBuf buf) {
            return new Open(buf.readResourceLocation(), buf.readBlockPos(), buf.readBoolean(), buf.readNbt(),
                    buf.readUtf(), buf.readVarInt(), buf.readBoolean());
        }

        static void handle(Open msg, Supplier<NetworkEvent.Context> context) {
            var ctx = context.get();
            ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ScriptSpawnerScreen.open(msg)));
            ctx.setPacketHandled(true);
        }
    }

    public record Save(ResourceLocation dimension, BlockPos pos, boolean vehicle, CompoundTag config) {
        static void write(Save msg, FriendlyByteBuf buf) {
            buf.writeResourceLocation(msg.dimension).writeBlockPos(msg.pos).writeBoolean(msg.vehicle);
            buf.writeNbt(msg.config);
        }

        static Save read(FriendlyByteBuf buf) {
            return new Save(buf.readResourceLocation(), buf.readBlockPos(), buf.readBoolean(), buf.readNbt());
        }

        static void handle(Save msg, Supplier<NetworkEvent.Context> context) {
            var ctx = context.get();
            ctx.enqueueWork(() -> {
                var player = ctx.getSender();
                if (player != null) msg.apply(player);
            });
            ctx.setPacketHandled(true);
        }

        public boolean apply(ServerPlayer player) {
            var level = player.serverLevel();
            if (config == null || !player.canUseGameMasterBlocks() || !level.dimension().location().equals(dimension)
                    || !player.position().closerThan(pos.getCenter(), 8) || !level.hasChunkAt(pos)
                    || !(level.getBlockEntity(pos) instanceof ScriptSpawnerBlockEntity block) || block.vehicle() != vehicle)
                return false;
            try {
                block.configure(level, config);
                player.displayClientMessage(SpawnerCommands.text("saved", config.getString("Type")), true);
                return true;
            } catch (IllegalArgumentException e) {
                player.displayClientMessage(SpawnerCommands.text("invalid", e.getMessage()), false);
                if (config.sizeInBytes() < 65536) open(player, block, this);
                return false;
            }
        }
    }
}
