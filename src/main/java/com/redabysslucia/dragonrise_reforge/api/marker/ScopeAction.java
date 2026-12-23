package com.redabysslucia.dragonrise_reforge.api.marker;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

record ScopeAction(Kind kind, ResourceLocation dimension, UUID id, int color, String label) {
    enum Kind { PLACE, DELETE, EDIT }

    void encode(FriendlyByteBuf buf) {
        buf.writeEnum(kind);
        buf.writeResourceLocation(dimension);
        if (kind != Kind.PLACE) buf.writeUUID(id);
        if (kind == Kind.EDIT) {
            buf.writeByte(color);
            buf.writeUtf(label, TaskScope.NAME_LENGTH);
        }
    }

    static ScopeAction decode(FriendlyByteBuf buf) {
        var kind = buf.readEnum(Kind.class);
        return new ScopeAction(kind, buf.readResourceLocation(), kind == Kind.PLACE ? null : buf.readUUID(),
                kind == Kind.EDIT ? buf.readUnsignedByte() : 0,
                kind == Kind.EDIT ? buf.readUtf(TaskScope.NAME_LENGTH) : "");
    }
}
