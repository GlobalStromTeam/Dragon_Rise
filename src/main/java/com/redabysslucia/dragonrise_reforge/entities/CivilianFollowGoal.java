package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** One escort per civilian. Only this goal owns the follow path, never the escape path. */
@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class CivilianFollowGoal extends Goal {
    // A chunk can unload and return during a rescue. Don't reattach to a new login or respawn.
    private static final Map<ServerPlayer, UUID> SESSIONS = new WeakHashMap<>();
    private final CivilianEntity mob;
    private UUID owner, session;
    private boolean restoreNoAi, active, moving;
    private int nextPath;
    private long lastClick = Long.MIN_VALUE;
    private UUID lastUser;

    CivilianFollowGoal(CivilianEntity mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    // EntityInteract runs before Mob.interact consumes leads, name tags or spawn eggs.
    // Leave INTERACT_AT on its normal PASS path. Both sides consume the general interaction.
    @SubscribeEvent
    public static void use(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof CivilianEntity civilian) || !civilian.isAlive()) return;
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || player instanceof FakePlayer || player.hasDisconnected() || !player.isAlive() || player.isSpectator()
                || player.level() != civilian.level()) return;
        civilian.follow.toggle(player);
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SESSIONS.remove(player);
    }

    @SubscribeEvent public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) SESSIONS.remove(player);
    }

    @SubscribeEvent public static void replaced(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer player) SESSIONS.remove(player);
    }

    @Nullable ServerPlayer leader() {
        if (owner == null || !mob.isAlive() || !(mob.level() instanceof ServerLevel level)) return null;
        if (level.getEntity(owner) instanceof ServerPlayer player && player.isAlive()
                && player.level() == level && !player.hasDisconnected() && !player.isSpectator() && session.equals(SESSIONS.get(player))) return player;
        return null;
    }

    private void toggle(ServerPlayer player) {
        validate();
        if (owner != null && !owner.equals(player.getUUID())) {
            message(player, "busy");
            return;
        }
        // Debounce repeated packets per NPC. A click on another civilian is independent.
        long now = mob.level().getGameTime();
        boolean repeated = player.getUUID().equals(lastUser) && now < lastClick + 6;
        lastClick = now;
        lastUser = player.getUUID();
        if (repeated) return;
        if (owner != null) {
            clear();
            message(player, "stop");
        } else {
            owner = player.getUUID();
            session = SESSIONS.computeIfAbsent(player, ignored -> UUID.randomUUID());
            // Map makers sometimes freeze waiting civilians. Restore this flag on release.
            restoreNoAi = mob.isNoAi();
            if (restoreNoAi) mob.setNoAi(false);
            message(player, "start");
        }
    }

    private void message(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable("message.dragonrise_reforge.civilian.follow." + key,
                mob.getDisplayName()), true);
    }

    void validate() {
        if (owner != null && leader() == null) clear();
    }

    private void clear() {
        if (active) stop();
        owner = session = null;
        if (restoreNoAi) mob.setNoAi(true);
        restoreNoAi = false;
    }

    void save(CompoundTag tag) {
        if (owner == null) return;
        tag.putUUID("FollowPlayer", owner);
        tag.putUUID("FollowSession", session);
        if (restoreNoAi) tag.putBoolean("RestoreNoAI", true);
    }

    void load(CompoundTag tag) {
        if (tag.hasUUID("FollowPlayer") && tag.hasUUID("FollowSession")) {
            owner = tag.getUUID("FollowPlayer");
            session = tag.getUUID("FollowSession");
            restoreNoAi = tag.getBoolean("RestoreNoAI");
        }
    }

    @Override public boolean canUse() {
        return !mob.isPassenger() && leader() != null;
    }

    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() {
        active = true;
        nextPath = 0;
        mob.getNavigation().stop();
    }

    @Override public void stop() {
        active = moving = false;
        mob.getNavigation().stop();
    }

    @Override public void tick() {
        var player = leader();
        if (player == null) return;
        var nav = mob.getNavigation();
        double distance = mob.distanceToSqr(player);
        mob.getLookControl().setLookAt(player, 30, 30);
        // Keep the MOVE flag at rest so idle strolling cannot pull a waiting civilian away.
        if (distance <= (moving ? 2.1 * 2.1 : 3.4 * 3.4) && mob.hasLineOfSight(player)) {
            if (moving) nav.stop();
            moving = false;
            return;
        }
        if (mob.tickCount < nextPath || !mob.onGround() && !mob.isInWater()) return;
        if (!CombatWork.of(mob.level()).path()) {
            nextPath = mob.tickCount + 1 + Math.floorMod(mob.getId(), 4);
            return;
        }
        // A partial route is useful when the player is riding a vehicle or beyond follow range.
        // Never teleport through a wall or directly into a rescue zone.
        moving = nav.moveTo(player, distance > 8 * 8 ? 1.32 : 1.12);
        nextPath = mob.tickCount + (moving ? 8 : 20) + Math.floorMod(mob.getId(), 4);
    }
}
