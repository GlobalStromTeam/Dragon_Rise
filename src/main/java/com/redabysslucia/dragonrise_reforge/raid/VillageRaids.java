package com.redabysslucia.dragonrise_reforge.raid;

import com.redabysslucia.dragonrise_reforge.Dragonrise_reforge;
import com.redabysslucia.dragonrise_reforge.entities.BattleOrders;
import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = Dragonrise_reforge.MODID)
public final class VillageRaids extends SavedData {
    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, Dragonrise_reforge.MODID);
    public static final RegistryObject<MobEffect> OMEN = EFFECTS.register("terror_omen",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0xb52f32) {});
    private static final TagKey<Structure> TOWNS = TagKey.create(Registries.STRUCTURE,
            ResourceLocation.fromNamespaceAndPath("drcity", "towns"));
    static final String EVENT = "DragonRiseAssault", CENTER = "DragonRiseAssaultCenter";
    final Map<UUID, VillageAssault> active = new HashMap<>();
    private final Map<BlockPos, Long> cooldowns = new HashMap<>();

    static VillageRaids get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(VillageRaids::load, VillageRaids::new, "dragonrise_village_raids");
    }

    static boolean defender(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator();
    }

    static boolean enabled(ServerLevel level) {
        return raidsAllowed(level) && level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING);
    }

    // Adventure maps normally disable random spawns. Command waves are explicit summons.
    private static boolean raidsAllowed(ServerLevel level) {
        return level.getDifficulty() != Difficulty.PEACEFUL
                && !level.getGameRules().getBoolean(GameRules.RULE_DISABLE_RAIDS);
    }

    public static boolean isRaider(LivingEntity mob) {
        return mob instanceof TerroristEntity && mob.getPersistentData().hasUUID(EVENT);
    }

    public static BlockPos center(LivingEntity mob) {
        return BlockPos.of(mob.getPersistentData().getLong(CENTER));
    }

    public static boolean attacksResident(LivingEntity mob, LivingEntity other) {
        return (other instanceof Villager || other instanceof IronGolem)
                && isRaider(mob) && other.blockPosition().closerThan(center(mob), 64);
    }

    public static void killed(TerroristEntity victim, LivingEntity killer) {
        if (!(victim.level() instanceof ServerLevel level)) return;
        if (isRaider(victim)) {
            VillageRaids data = get(level.getServer().overworld());
            var raid = data.active.get(victim.getPersistentData().getUUID(EVENT));
            if (raid != null && raid.attackers.remove(victim.getUUID())) data.setDirty();
            return;
        }
        if (BattleOrders.tagged(victim, "dr_mission") || BattleOrders.tagged(victim, "dr_no_omen")) return;
        if (!(killer instanceof ServerPlayer player) || !defender(player) || !enabled(level)) return;
        var previous = player.getEffect(OMEN.get());
        int tier = previous == null ? 0 : Math.min(2, previous.getAmplifier()+1);
        player.addEffect(new MobEffectInstance(OMEN.get(), 24000, tier, false, true, true));
        if (previous == null) player.displayClientMessage(message("omen"), false);
    }

    // Track deaths separately from chunk visibility. Unloading the village is never a kill.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void residentDied(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Villager villager) || !(villager.level() instanceof ServerLevel level)) return;
        var data = get(level.getServer().overworld());
        for (var raid : data.active.values()) {
            if (raid.residents.remove(villager.getUUID())) data.setDirty();
        }
    }

    // Event-only entities can have been unloaded when their event finished.
    @SubscribeEvent
    public static void cleanUp(LivingEvent.LivingTickEvent event) {
        var entity = event.getEntity();
        if (!(entity instanceof TerroristEntity || entity instanceof Villager) || entity.tickCount % 20 != 0
                || !(entity.level() instanceof ServerLevel level) || !entity.getPersistentData().hasUUID(EVENT)) return;
        var raid = get(level.getServer().overworld()).active.get(entity.getPersistentData().getUUID(EVENT));
        if (raid == null || level.dimension() != Level.OVERWORLD) entity.discard();
    }

    @SubscribeEvent
    public static void levelTick(TickEvent.LevelTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level
                && level.dimension() == Level.OVERWORLD && level.getGameTime() % 20 == 0) get(level).tick(level, level.getGameTime());
    }

    void tick(ServerLevel level, long now) {
        if (cooldowns.values().removeIf(until -> until <= now)) setDirty();
        boolean enabled = enabled(level);
        for (var iterator = active.values().iterator(); iterator.hasNext();) {
            var raid = iterator.next();
            if (raid.tick(level, raid.commanded ? raidsAllowed(level) : enabled, now)) {
                iterator.remove();
                if (!raid.commanded) cooldowns.put(raid.site, now + 24000);
            }
            setDirty();
        }
        if (!enabled) return;
        for (var player : level.players()) {
            if (defender(player) && player.hasEffect(OMEN.get())) tryStart(level, player, now);
        }
    }

    // Controlled raids use their own temporary villagers. Never abort a survival raid by proximity.
    public static boolean command(ServerLevel level, BlockPos site, int tier) {
        if (level.dimension() != Level.OVERWORLD || !level.hasChunkAt(site)
                || !level.getWorldBorder().isWithinBounds(site)) return false;
        var data = get(level);
        if (tier == 0) {
            var raid = data.active.values().stream().filter(r -> r.commanded && r.site.closerThan(site, 32))
                    .findFirst().orElse(null);
            if (raid == null) return false;
            data.active.remove(raid.id);
            raid.stop(level);
        } else {
            if (tier < 1 || tier > 3 || !raidsAllowed(level) || level.isRaided(site)
                    || data.active.values().stream().anyMatch(r -> r.site.closerThan(site, 112))) return false;
            var raid = new VillageAssault(site, site, tier, level.getGameTime());
            raid.commanded = true;
            if (!raid.addEvacuees(level)) return false;
            data.active.put(raid.id, raid);
            raid.warn(level);
        }
        data.setDirty();
        return true;
    }

    private boolean occupied(BlockPos site) {
        return cooldowns.keySet().stream().anyMatch(p -> p.closerThan(site, 112))
                || active.values().stream().anyMatch(r -> r.site.closerThan(site, 112));
    }

    private void tryStart(ServerLevel level, ServerPlayer player, long now) {
        BlockPos pos = player.blockPosition();
        if (occupied(pos) || level.isRaided(pos)) return;
        var structures = level.structureManager();
        var town = structures.getStructureWithPieceAt(pos, TOWNS);
        // POIs also cover player-built villages. A generated village may still be
        // waiting for residents to claim beds when its first visitor arrives.
        if (!town.isValid() && !level.isCloseToVillage(pos, 2)
                && !structures.getStructureWithPieceAt(pos, StructureTags.VILLAGE).isValid()) return;
        var people = level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(48, 20, 48), Villager::isAlive);
        if (people.isEmpty() && !town.isValid()) return;
        var focus = people.stream().min(Comparator.comparingDouble(player::distanceToSqr))
                .map(Villager::blockPosition).orElse(pos);
        // A sprawling town has a single cooldown, even when entered from opposite gates.
        var site = town.isValid() ? town.getBoundingBox().getCenter() : focus;
        if (occupied(site) || level.isRaided(focus)) return;
        int tier = Math.min(3, player.getEffect(OMEN.get()).getAmplifier()+1);
        var raid = new VillageAssault(site, focus, tier, now);
        for (var person : people) {
            if (person.blockPosition().closerThan(focus, 64)) raid.residents.add(person.getUUID());
        }
        if (raid.residents.isEmpty() && !raid.addEvacuees(level)) return;
        active.put(raid.id, raid);
        player.removeEffect(OMEN.get());
        raid.warn(level);
        setDirty();
    }

    static Component message(String key, Object... args) {
        return Component.translatable("raid.dragonrise_reforge." + key, args);
    }

    @Override public CompoundTag save(CompoundTag tag) {
        ListTag events = new ListTag(), resting = new ListTag();
        for (var raid : active.values()) events.add(raid.save());
        cooldowns.forEach((site, until) -> {
            var entry = new CompoundTag();
            entry.putLong("Site", site.asLong());
            entry.putLong("Until", until);
            resting.add(entry);
        });
        tag.put("Events", events);
        tag.put("Cooldowns", resting);
        return tag;
    }

    static VillageRaids load(CompoundTag tag) {
        var data = new VillageRaids();
        for (var entry : tag.getList("Events", Tag.TAG_COMPOUND)) {
            var raid = new VillageAssault((CompoundTag) entry);
            data.active.put(raid.id, raid);
        }
        for (var entry : tag.getList("Cooldowns", Tag.TAG_COMPOUND)) {
            var rest = (CompoundTag) entry;
            data.cooldowns.put(BlockPos.of(rest.getLong("Site")), rest.getLong("Until"));
        }
        return data;
    }
}
