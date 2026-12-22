package com.redabysslucia.dragonrise_reforge.sensor;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.eventbus.api.Event;

import javax.annotation.Nullable;
import java.util.UUID;

/** Server-side observation. A departing entity can already be gone from this level. */
public final class EntitySensorEvent extends Event {
    public final ServerLevel level;
    public final EntitySensorBlockEntity sensor;
    public final boolean entering;
    public final UUID entityId;
    @Nullable public final Entity entity;
    @Nullable public final ResourceLocation eventId;
    public final int count;

    EntitySensorEvent(ServerLevel level, EntitySensorBlockEntity sensor, boolean entering,
                      UUID id, @Nullable ResourceLocation eventId) {
        this.level = level;
        this.sensor = sensor;
        this.entering = entering;
        this.entityId = id;
        this.entity = level.getEntity(id);
        this.eventId = eventId;
        this.count = sensor.count();
    }
}
