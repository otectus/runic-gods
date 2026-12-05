package com.otectus.runic_gods.devotion;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Every devotion objective handler this build implements. An objective in data
 * names one of these; the handler decides what counts as progress and the
 * shared accounting in {@link ObjectiveProgress} decides what that progress is
 * worth.
 *
 * Contract types are issued explicitly - the player begins one from the
 * status screen or with {@code /runic_gods devotion begin} - and carry a
 * seeded target and a deadline; the rest progress from ordinary play.
 */
public enum ObjectiveType {
    /** Craft equipment of distinct categories (tags). */
    CRAFT_CATEGORY(false),
    /** Repair a genuinely damaged item at an anvil, paying material and experience. */
    REPAIR(false),
    /** Craft a seeded order of items before the deadline. */
    COMMISSION(true),
    /** Reach a seeded waypoint before the deadline. */
    TIMED_ROUTE(true),
    /** Strike a target block in an even cadence. */
    RHYTHM(false),
    /** Finish one of the god's contracts with time to spare. */
    RESERVED_TIME(false),
    /** Defeat hostile creatures, optionally of distinct kinds or a filter. */
    DISTINCT_KILLS(false),
    /** Defend a designated ally from the creatures attacking it. */
    PROTECT_WARD(true),
    /** Defeat hostile creatures without leaving a ring. */
    HOLD_GROUND(true),
    /** Trade for distinct goods with villagers, never buying back what you sold. */
    VARIED_TRADES(false),
    /** Bring a seeded tithe to your monument before the deadline. */
    DELIVERY(true),
    /** Defeat hostile creatures near a village meeting point. */
    SETTLEMENT_DEFENSE(false),
    /** Leave a candle or flower where you last died. */
    MEMORIAL(false),
    /** Recover your own dropped belongings after a death. */
    RECOVER_BELONGINGS(false),
    /** Enchant items of distinct categories. */
    ENCHANT_CATEGORY(false),
    /** Brew distinct potions. */
    BREW_DISTINCT(false),
    /** Afflict hostile creatures with distinct effects. */
    AFFLICT_DISTINCT(false),
    /** Stake favor on a seeded task. */
    WAGER(true),
    /** Defeat hostile creatures under distinct risks. */
    RISK_KILLS(false),
    /** Carry a seeded mark while hunting. */
    MARKED_HUNT(true),
    /** Harvest a mature crop and replant the same plot. */
    HARVEST_REPLANT(false),
    /** Heal the missing health of legitimate allies. */
    HEAL_ALLIES(false),
    /** Plant saplings and flowers of several kinds on natural ground. */
    PLANT_HABITAT(false);

    private final boolean contract;

    ObjectiveType(boolean contract) {
        this.contract = contract;
    }

    public boolean contract() {
        return contract;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    @Nullable
    public static ObjectiveType byKey(@Nullable String key) {
        if (key == null) {
            return null;
        }
        for (ObjectiveType type : values()) {
            if (type.key().equals(key)) {
                return type;
            }
        }
        return null;
    }
}
