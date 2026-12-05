package com.otectus.runic_gods.monument.ritual;

/**
 * One monument ritual. {@link #plan} describes exactly what it would cost and
 * do and never changes anything; {@link #perform} runs only on a plan that was
 * just re-made from live state, and returns false - having changed nothing -
 * when it cannot complete, so a failed ritual starts no cooldown and spends nothing.
 */
public interface Ritual {

    RitualPlan plan(RitualContext context);

    boolean perform(RitualContext context, RitualPlan plan);
}
