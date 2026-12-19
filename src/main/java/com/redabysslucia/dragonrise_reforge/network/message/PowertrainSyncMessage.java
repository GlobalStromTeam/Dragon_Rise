package com.redabysslucia.dragonrise_reforge.network.message;

import com.google.gson.Gson;
import com.redabysslucia.dragonrise_reforge.powertrain.PowertrainSpecLoader;
import com.redabysslucia.dragonrise_reforge.powertrain.PowertrainSpecLoader.Profile;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** 入服和 /reload 时同步已解析的参数。客户端资源重载不再改变动力学。 */
public record PowertrainSyncMessage(Map<ResourceLocation, Profile> profiles) {
    private static final Gson GSON = new Gson();

    public static void encode(PowertrainSyncMessage msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.profiles.size());
        msg.profiles.forEach((id, profile) -> {
            buf.writeResourceLocation(id);
            buf.writeUtf(GSON.toJson(profile));
        });
    }

    public static PowertrainSyncMessage decode(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        Map<ResourceLocation, Profile> next = new HashMap<>();
        for (int i = 0; i < size; i++) {
            next.put(buf.readResourceLocation(), GSON.fromJson(buf.readUtf(), Profile.class));
        }
        return new PowertrainSyncMessage(next);
    }

    public static void handle(PowertrainSyncMessage msg, Supplier<NetworkEvent.Context> ctx) {
        var context = ctx.get();
        context.enqueueWork(() -> {
            // 内置服务器已发布同一份只读快照，避免客户端的旧包覆盖刚重载的数据。
            if (ServerLifecycleHooks.getCurrentServer() == null) PowertrainSpecLoader.replaceAll(msg.profiles);
        });
        context.setPacketHandled(true);
    }
}
