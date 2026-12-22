package com.redabysslucia.dragonrise_reforge.sensor;

import com.redabysslucia.dragonrise_reforge.client.EntitySensorScreen;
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

public final class SensorPackets {
    private SensorPackets() {}

    public static void register() {
        ModNetwork.playToClient(Open.class, Open::write, Open::read, Open::handle);
        ModNetwork.playToServer(Save.class, Save::write, Save::read, Save::handle);
    }

    static void open(ServerPlayer editor, EntitySensorBlockEntity block, CompoundTag draft, String error) {
        var message = new Open(editor.level().dimension().location(), block.getBlockPos(),
                draft == null ? block.config().save() : draft, block.count(), block.spent(), error);
        ModNetwork.PACKET_HANDLER.send(PacketDistributor.PLAYER.with(() -> editor), message);
    }

    public record Open(ResourceLocation dimension, BlockPos pos, CompoundTag config, int count, boolean spent, String error) {
        static void write(Open msg, FriendlyByteBuf buf) {
            buf.writeResourceLocation(msg.dimension).writeBlockPos(msg.pos).writeNbt(msg.config).writeVarInt(msg.count);
            buf.writeBoolean(msg.spent);
            buf.writeUtf(msg.error);
        }

        static Open read(FriendlyByteBuf buf) {
            return new Open(buf.readResourceLocation(), buf.readBlockPos(), buf.readNbt(), buf.readVarInt(),
                    buf.readBoolean(), buf.readUtf());
        }

        static void handle(Open msg, Supplier<NetworkEvent.Context> context) {
            var ctx = context.get();
            ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> EntitySensorScreen.open(msg)));
            ctx.setPacketHandled(true);
        }
    }

    public record Save(ResourceLocation dimension, BlockPos pos, CompoundTag config, boolean reset) {
        static void write(Save msg, FriendlyByteBuf buf) {
            buf.writeResourceLocation(msg.dimension).writeBlockPos(msg.pos).writeNbt(msg.config).writeBoolean(msg.reset);
        }

        static Save read(FriendlyByteBuf buf) {
            return new Save(buf.readResourceLocation(), buf.readBlockPos(), buf.readNbt(), buf.readBoolean());
        }

        static void handle(Save msg, Supplier<NetworkEvent.Context> context) {
            var ctx = context.get();
            ctx.enqueueWork(() -> {
                var editor = ctx.getSender();
                if (editor != null) msg.apply(editor);
            });
            ctx.setPacketHandled(true);
        }

        boolean apply(ServerPlayer editor) {
            var level = editor.serverLevel();
            if (!editor.canUseGameMasterBlocks() || !level.dimension().location().equals(dimension)
                    || !editor.position().closerThan(pos.getCenter(), 8) || !level.hasChunkAt(pos)
                    || !(level.getBlockEntity(pos) instanceof EntitySensorBlockEntity sensor)
                    || config == null || config.sizeInBytes() > 16384) return false;
            try {
                sensor.configure(SensorConfig.parse(config));
                if (reset) sensor.reset();
                editor.displayClientMessage(SensorCommands.text(reset ? "reset" : "saved"), true);
                return true;
            } catch (IllegalArgumentException invalid) {
                open(editor, sensor, config, invalid.getMessage());
                return false;
            }
        }
    }
}
