package com.redabysslucia.dragonrise_reforge.spawner;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/** Synchronous server-side Forge hooks for one activation. Only actual spawns produce Spawned. */
public abstract class ScriptSpawnerEvent extends Event {
    public enum Cause { REDSTONE, DIRECT, EVENT }

    public final ServerLevel level;
    public final ScriptSpawnerBlockEntity spawner;
    public final Cause cause;

    private ScriptSpawnerEvent(ServerLevel level, ScriptSpawnerBlockEntity spawner, Cause cause) {
        this.level = level;
        this.spawner = spawner;
        this.cause = cause;
    }

    @Cancelable
    public static final class Before extends ScriptSpawnerEvent {
        Before(ServerLevel level, ScriptSpawnerBlockEntity spawner, Cause cause) {
            super(level, spawner, cause);
        }
    }

    public static final class Spawned extends ScriptSpawnerEvent {
        public final Entity entity;
        Spawned(ServerLevel level, ScriptSpawnerBlockEntity spawner, Cause cause, Entity entity) {
            super(level, spawner, cause);
            this.entity = entity;
        }
    }
}
