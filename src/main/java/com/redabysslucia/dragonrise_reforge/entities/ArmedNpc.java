package com.redabysslucia.dragonrise_reforge.entities;

import com.redabysslucia.dragonrise_reforge.entities.TerroristEntity.DeathEffect;

public interface ArmedNpc {
    CombatantState combat();

    default boolean hiddenInVehicle() { return combat().hiddenInVehicle(); }
    default boolean canUseHands() { return combat().canUseHands(); }
    default DeathEffect deathEffect() { return combat().deathEffect(); }
    default boolean hasDeathEffect() { return deathEffect() != DeathEffect.NONE; }
    default boolean headShattered() { return deathEffect() == DeathEffect.HEADSHOT; }
}
