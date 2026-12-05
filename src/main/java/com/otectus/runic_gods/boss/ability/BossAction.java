package com.otectus.runic_gods.boss.ability;

import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

/**
 * A single executable boss ability plus the timing that shapes it into a
 * telegraph / execute / recovery beat.
 *
 * @param animation optional action clip played when the telegraph opens
 */
public record BossAction(
        ResourceLocation id,
        int telegraphTicks,
        int recoveryTicks,
        String tracking,
        boolean requiresLosAtRelease,
        boolean interruptible,
        Consumer<ActionContext> execute,
        @Nullable String animation
) {
    /** Builds an action with no clip of its own. */
    public BossAction(ResourceLocation id, int telegraphTicks, int recoveryTicks, String tracking,
                      boolean requiresLosAtRelease, boolean interruptible,
                      Consumer<ActionContext> execute) {
        this(id, telegraphTicks, recoveryTicks, tracking, requiresLosAtRelease, interruptible,
                execute, null);
    }

    /** Builds an action with the profile's own default timing. */
    public static BossAction of(ResourceLocation id, int telegraphTicks, int recoveryTicks,
                                Consumer<ActionContext> execute) {
        return new BossAction(id, telegraphTicks, recoveryTicks,
                GodDefinition.SpellEntry.TRACKING_TARGET, false, false, execute);
    }

    /** Returns a copy whose timing fields come from the spell entry that selected it. */
    public BossAction withTiming(GodDefinition.SpellEntry entry) {
        if (entry == null) return this;
        String aim = GodDefinition.SpellEntry.TRACKING_TARGET.equals(tracking) ? entry.tracking() : tracking;
        return new BossAction(id, entry.telegraphTicks(), entry.recoveryTicks(), aim,
                requiresLosAtRelease || entry.requiresLosAtRelease(), interruptible || entry.interruptible(), execute, animation);
    }

    /** Returns a copy that plays {@code clip} when its telegraph opens. */
    public BossAction withAnimation(String clip) {
        return new BossAction(id, telegraphTicks, recoveryTicks, tracking,
                requiresLosAtRelease, interruptible, execute, clip);
    }
}
