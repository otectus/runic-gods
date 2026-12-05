package com.otectus.runic_gods.monument.ritual;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What a ritual would do, computed without touching anything.
 *
 * {@code details} are the preview lines - cost, targets, duration, workpiece.
 * {@code fingerprint} names everything the promise depends on (the workpiece's
 * identity, the cost, a seeded draw); a confirmation only commits when a fresh
 * plan has the same fingerprint, so a changed hand or a new draw starts over.
 * {@code data} carries values the commit needs from the plan it re-made.
 */
public record RitualPlan(@Nullable Component refusal, List<Component> details, String fingerprint, CompoundTag data) {

    public static RitualPlan refuse(Component reason) {
        return new RitualPlan(reason, List.of(), "", new CompoundTag());
    }

    public static RitualPlan of(String fingerprint, CompoundTag data, List<Component> details) {
        return new RitualPlan(null, List.copyOf(details), fingerprint, data);
    }

    public static RitualPlan of(String fingerprint, List<Component> details) {
        return of(fingerprint, new CompoundTag(), details);
    }

    public boolean refused() {
        return refusal != null;
    }
}
