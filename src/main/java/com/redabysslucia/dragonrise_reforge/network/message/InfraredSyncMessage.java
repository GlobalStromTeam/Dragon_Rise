package com.redabysslucia.dragonrise_reforge.network.message;

import com.redabysslucia.dragonrise_reforge.client.InfraredRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/** 每个观察者所在维度内的完整快照。光束终点使用相对坐标，避免大坐标下的浮点抖动。 */
public record InfraredSyncMessage(ResourceLocation dimension, List<Flash> flashes, List<Beam> beams) {
    public static final int RANGE = 2000;
    public record Flash(int id, Vec3 position, long started) {}
    public record Beam(int playerId, Vec3 start, Vec3 end, boolean wide, boolean hit) {}

    public static void encode(InfraredSyncMessage message, FriendlyByteBuf buf) {
        buf.writeResourceLocation(message.dimension);
        buf.writeCollection(message.flashes, (out, flash) -> {
            out.writeVarInt(flash.id);
            writePoint(out, flash.position);
            out.writeLong(flash.started);
        });
        buf.writeCollection(message.beams, (out, beam) -> {
            out.writeVarInt(beam.playerId);
            writePoint(out, beam.start);
            Vec3 delta = beam.end.subtract(beam.start);
            out.writeFloat((float) delta.x).writeFloat((float) delta.y).writeFloat((float) delta.z);
            out.writeBoolean(beam.wide).writeBoolean(beam.hit);
        });
    }

    public static InfraredSyncMessage decode(FriendlyByteBuf buf) {
        return new InfraredSyncMessage(buf.readResourceLocation(),
                buf.readList(in -> new Flash(in.readVarInt(), readPoint(in), in.readLong())),
                buf.readList(in -> {
                    int id = in.readVarInt();
                    Vec3 start = readPoint(in);
                    return new Beam(id, start, start.add(in.readFloat(), in.readFloat(), in.readFloat()),
                            in.readBoolean(), in.readBoolean());
                }));
    }

    private static void writePoint(FriendlyByteBuf buf, Vec3 point) {
        buf.writeDouble(point.x).writeDouble(point.y).writeDouble(point.z);
    }

    private static Vec3 readPoint(FriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    public static void handle(InfraredSyncMessage message, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> InfraredRenderer.accept(message));
        ctx.get().setPacketHandled(true);
    }
}
