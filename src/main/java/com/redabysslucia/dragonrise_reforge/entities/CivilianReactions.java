package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.init.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** Server-owned voice timing. A failed voice roll never suppresses the escape response. */
final class CivilianReactions {
    // Increasing priority. A direct injury can replace a queued gasp, never stack on top of it.
    private enum Cue {
        HELP(240, 120, .92f), STARTLE(80, 60, .67f), SCREAM(120, 80, .84f), HURT(32, 18, .78f);
        final int cooldown, jitter;
        final float volume;

        Cue(int cooldown, int jitter, float volume) {
            this.cooldown = cooldown;
            this.jitter = jitter;
            this.volume = volume;
        }
    }

    private final CivilianEntity mob;
    private final long[] available = new long[Cue.values().length];
    private long lastVoice = Long.MIN_VALUE;
    private Cue pending;
    private long due, freeAt;
    private float volume;

    CivilianReactions(CivilianEntity mob) { this.mob = mob; }

    long lastVoiceTime() { return lastVoice; }

    void help(Player player) {
        if (player.isAlive() && !player.isSpectator() && player != mob.getLastHurtByMob()
                && mob.distanceToSqr(player) <= 16 * 16) offer(Cue.HELP, 1);
    }

    void hurt() { offer(Cue.HURT, 1); }

    static void witness(LivingEntity victim) {
        var level = victim.level();
        if (level.isClientSide) return;
        for (var civilian : level.getEntitiesOfClass(CivilianEntity.class, victim.getBoundingBox().inflate(16))) {
            double dist = civilian.distanceToSqr(victim);
            if (civilian == victim || !civilian.isAlive() || dist > 16 * 16
                    || !CombatSenses.clear(civilian, civilian.getEyePosition(), victim.getEyePosition())) continue;
            civilian.alarm(victim.position());
            civilian.reactions.offer(Cue.SCREAM, dist <= 36 ? 1 : dist <= 100 ? .72 : .36);
        }
    }

    static void nearMiss(CivilianEntity civilian, Entity projectile, double distanceSqr) {
        Entity shooter = projectile instanceof Projectile p ? p.getOwner() : null;
        civilian.alarm(shooter == null ? new Vec3(projectile.xOld, projectile.yOld, projectile.zOld) : shooter.position());
        civilian.reactions.offer(Cue.STARTLE, distanceSqr <= 2.25 ? 1 : .55);
    }

    private void offer(Cue cue, double chance) {
        if (mob.level().isClientSide || !mob.isAlive() || mob.isSilent()) return;
        long now = mob.level().getGameTime();
        if (now < available[cue.ordinal()] || now < freeAt
                || pending != null && pending.ordinal() >= cue.ordinal()) return;
        // Also debounce failed rolls, so automatic fire can't turn every distant pass into a shout.
        available[cue.ordinal()] = now + 20;
        var random = mob.getRandom();
        if (chance < 1 && random.nextFloat() >= chance) return;

        var nearby = mob.level().getEntitiesOfClass(CivilianEntity.class, mob.getBoundingBox().inflate(12),
                c -> c != mob && c.isAlive() && !c.isSilent() && c.distanceToSqr(mob) <= 144);
        int voices = 0;
        for (var other : nearby) {
            if (other.reactions.pending != null || now < other.lastVoiceTime() + 26) voices++;
        }
        // Each NPC remains a separate positional source. Reserve headroom for direct injuries.
        if (voices >= (cue == Cue.HURT ? 8 : 6)) return;
        int crowd = Math.min(8, nearby.size() + 1);
        volume = cue.volume / (float) Math.sqrt(1 + .55 * (crowd - 1));
        int delay = crowd == 1 ? 0 : random.nextInt(cue == Cue.HURT ? 3 : 13);
        pending = cue;
        due = now + delay;
        if (delay == 0) tick();
    }

    void tick() {
        if (pending == null) return;
        long now = mob.level().getGameTime();
        if (now < due) return;
        var cue = pending;
        pending = null;
        if (mob.isSilent() || !mob.isAlive() || now > due + 20) return;
        var voice = ModSounds.civilian(mob.female(), mob.voiceVariant());
        var sound = switch (cue) {
            case HELP -> voice.help();
            case STARTLE -> voice.startle();
            case SCREAM -> voice.scream();
            case HURT -> voice.hurt();
        };
        lastVoice = now;
        // Leave each line room to finish while other people can still speak over it.
        freeAt = now + (cue == Cue.HELP || cue == Cue.SCREAM ? 40 : 24);
        available[cue.ordinal()] = now + cue.cooldown + mob.getRandom().nextInt(cue.jitter + 1);
        mob.level().playSound(null, mob, sound.get(), SoundSource.NEUTRAL, volume, 1.0f);
    }
}
