package com.otectus.runic_gods.offering;

import com.otectus.runic_gods.capability.EvidenceLedger;
import com.otectus.runic_gods.data.GodDefinition;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Everything one offering would do, computed without touching anything.
 *
 * A preview shows this; a commit computes it again from the live hand and
 * applies exactly what the new evaluation says. Nothing here reserves or
 * authorizes anything, so a stale preview can never be cashed in.
 *
 * @param refusal          why nothing would be accepted, or null
 * @param offered          a copy of exactly the units that would be consumed
 * @param requested        units asked for (bounded by the held stack)
 * @param accepted         units that would be consumed
 * @param limit            why {@code accepted} is below {@code requested}
 * @param favor            favor submitted to the worship transaction, before the profile's gain multiplier
 * @param favorGain        the expected rise in favor, after the multiplier and the cap
 * @param undiminished     the accepted units at full value, for the diminishing-returns percentage
 * @param maintenanceOnly  no favor can be gained (cap reached or gains disabled); only grace is renewed
 * @param graceRenewalMs   the grace window an accepted offering renews, on the player's clock
 * @param evidence         evidence kinds each accepted unit spends
 * @param category         the ledger category this offering counts against
 * @param categoryCount    recent accepted units of that category, decayed to now
 * @param remainderPerUnit what each consumed unit leaves behind (a bucket, a bottle), or empty
 * @param protection       why a quick offering must not take this stack, or null
 * @param contentRevision  the data generation the evaluation was made against
 */
public record OfferingEvaluation(
        @Nullable Component refusal,
        @Nullable GodDefinition god,
        ItemStack offered,
        int requested,
        int accepted,
        Limit limit,
        float favor,
        float favorGain,
        float undiminished,
        boolean maintenanceOnly,
        long graceRenewalMs,
        Set<EvidenceLedger.Kind> evidence,
        String category,
        double categoryCount,
        ItemStack remainderPerUnit,
        @Nullable OfferingProtection.Reason protection,
        long contentRevision
) {

    /** Why fewer units are accepted than were requested. */
    public enum Limit {
        NONE,
        /** The player holds credit for fewer units than they offered. */
        EVIDENCE,
        /** Further units of this category would be worth less than the minimum. */
        EXHAUSTED,
        /** These units already fill the player's favor. */
        FAVOR_CAP,
        /** More than one bulk offering may take. */
        BULK_LIMIT
    }

    public static OfferingEvaluation refuse(Component reason, int requested, long revision) {
        return new OfferingEvaluation(reason, null, ItemStack.EMPTY, requested, 0, Limit.NONE, 0f, 0f, 0f,
                false, 0L, Set.of(), "", 0.0, ItemStack.EMPTY, null, revision);
    }

    public boolean refused() {
        return refusal != null;
    }

    /** Evidence credits spent per kind: one per accepted unit. */
    public int evidenceCost() {
        return evidence.isEmpty() ? 0 : accepted;
    }

    /** The share of full value these units are worth after recent offerings, in percent. */
    public float valuePercent() {
        return undiminished <= 0f ? 100f : Math.min(100f, favor / undiminished * 100f);
    }

    public boolean diminished() {
        return valuePercent() < 99.5f;
    }
}
