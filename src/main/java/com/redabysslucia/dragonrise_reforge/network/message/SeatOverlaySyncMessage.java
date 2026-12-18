package com.redabysslucia.dragonrise_reforge.network.message;

import com.redabysslucia.dragonrise_reforge.client.overlay.SeatOverlayTextureLoader;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 座位 HUD 覆盖表同步（服务器 → 客户端）。
 *
 * <p>载具座位数据（{@code data/<ns>/sbw/vehicles/*.json}）只存在于服务端资源包，
 * 客户端资源管理器看不到 {@code data/}，所以由服务端解析完
 * {@link SeatOverlayTextureLoader} 之后把「载具 → 座位 → 贴图」表推下来；
 * 进服与 {@code /reload} 时自动触发（{@code OnDatapackSyncEvent}）。</p>
 */
public class SeatOverlaySyncMessage {

    private final Map<ResourceLocation, Map<Integer, String>> table;

    public SeatOverlaySyncMessage(Map<ResourceLocation, Map<Integer, String>> table) {
        this.table = table == null ? Map.of() : table;
    }

    public static void encode(SeatOverlaySyncMessage msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.table.size());
        for (var entry : msg.table.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            var perSeat = entry.getValue();
            buf.writeVarInt(perSeat.size());
            for (var seat : perSeat.entrySet()) {
                buf.writeVarInt(seat.getKey());
                buf.writeUtf(seat.getValue() == null ? "" : seat.getValue());
            }
        }
    }

    public static SeatOverlaySyncMessage decode(FriendlyByteBuf buf) {
        int vehicles = buf.readVarInt();
        Map<ResourceLocation, Map<Integer, String>> table = new LinkedHashMap<>();
        for (int i = 0; i < vehicles; i++) {
            ResourceLocation id = buf.readResourceLocation();
            int seats = buf.readVarInt();
            Map<Integer, String> perSeat = new HashMap<>();
            for (int j = 0; j < seats; j++) {
                int seat = buf.readVarInt();
                String path = buf.readUtf();
                perSeat.put(seat, path);
            }
            table.put(id, perSeat);
        }
        return new SeatOverlaySyncMessage(table);
    }

    public static void handle(SeatOverlaySyncMessage msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            if (net.minecraftforge.fml.loading.FMLEnvironment.dist != net.minecraftforge.api.distmarker.Dist.CLIENT) {
                return;
            }
            SeatOverlayTextureLoader.replaceAll(msg.table);
        });
        ctx.get().setPacketHandled(true);
    }
}
