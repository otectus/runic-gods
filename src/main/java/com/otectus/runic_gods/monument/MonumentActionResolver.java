package com.otectus.runic_gods.monument;

import net.minecraft.world.InteractionHand;

/**
 * Decides what one use of a monument means, from facts alone.
 *
 * The block's use handler and the client's contextual hint both ask this class,
 * so the control a hint describes is, by construction, the control the server
 * will run. Nothing here touches the world: the caller classifies the held items
 * and the player's standing, and gets back a single action.
 *
 * Offhand fallback is deliberate. Vanilla asks about the main hand first and
 * stops at the first consuming answer, so an empty main hand would always pray
 * and a rune or offering in the offhand could never be used. When the main hand
 * is empty and the offhand holds something the monument understands, the main
 * hand answers {@link Action#DEFER} and the offhand call does the work. An
 * offhand torch or shield is not "something the monument understands", so it
 * never steals the prayer.
 */
public final class MonumentActionResolver {

    /** What a held stack is, as far as a monument cares. */
    public enum ItemKind {
        EMPTY,
        /** A ritual relic of the monument's own god: its deity sigil or its locator. */
        MATCHING_SIGIL,
        /** A ritual relic of some other god. */
        OTHER_SIGIL,
        /** A challenge token of the monument's own god. */
        MATCHING_TOKEN,
        /** A challenge token of a rival of the monument's god, while rival contests are on. */
        RIVAL_TOKEN,
        OTHER_TOKEN,
        /** An item in {@code #runic_gods:apostasy_items}. */
        APOSTASY,
        /** Something the player's god would accept as an offering. */
        OFFERABLE,
        /** A placeable block that is not otherwise meaningful here. */
        BLOCK,
        /** Anything else, including runes and locators. */
        OTHER;

        boolean meaningful() {
            return this == MATCHING_SIGIL || this == OTHER_SIGIL || this == MATCHING_TOKEN || this == RIVAL_TOKEN
                    || this == OTHER_TOKEN || this == APOSTASY || this == OFFERABLE;
        }
    }

    /** The relationship between the player and the monument. */
    public enum Standing {
        /** The monument names no god yet. */
        UNCONSECRATED,
        /** The access policy does not admit this player. */
        NOT_PERMITTED,
        /** Admitted, but bound to another god or to none. */
        OTHER_FAITH,
        /** The owner, unbound, with the binding that raised this monument lost. */
        RECONCILABLE,
        /** Admitted and bound to the monument's god. */
        WORSHIPPER
    }

    public enum Action {
        /** Let vanilla continue: place the held block, or ask the other hand. */
        PASS,
        /** Main hand is empty but the offhand holds the real gesture. */
        DEFER,
        PRAY,
        CANCEL_PRAYER,
        /** Offer one accepted unit of the held stack. */
        OFFER,
        /** Preview, then confirm, offering the whole held stack. */
        OFFER_BULK,
        STATUS,
        /** Public view for someone who may not worship here. */
        PUBLIC_STATUS,
        RITUAL,
        /** Choose among the unlocked rituals: a plain use with the god's relic. */
        RITUAL_SELECT,
        WRONG_SIGIL,
        CHALLENGE,
        CHALLENGE_NEEDS_SNEAK,
        WRONG_TOKEN,
        FAITH_CHANGE,
        FAITH_CHANGE_NEEDS_SNEAK,
        RECONCILE,
        UNKNOWN_ITEM,
        NOT_PERMITTED,
        WRONG_GOD,
        UNCONSECRATED
    }

    private MonumentActionResolver() {
    }

    /**
     * @param hand     the hand vanilla is currently asking about
     * @param main     classification of the main-hand stack
     * @param off      classification of the offhand stack
     * @param sneaking whether the player is sneaking
     * @param praying  whether the player has an open prayer session
     */
    public static Action resolve(InteractionHand hand, ItemKind main, ItemKind off,
                                 boolean sneaking, boolean praying, Standing standing) {
        ItemKind held;
        if (hand == InteractionHand.MAIN_HAND) {
            if (main == ItemKind.EMPTY && off.meaningful()) {
                return Action.DEFER;
            }
            held = main;
        } else {
            // The main hand already had its turn; only act here on a deferral.
            if (main != ItemKind.EMPTY || !off.meaningful()) {
                return Action.PASS;
            }
            held = off;
        }

        if (sneaking && held == ItemKind.BLOCK) {
            // Sneak-placing a block against the monument is ordinary building.
            return Action.PASS;
        }

        switch (standing) {
            case UNCONSECRATED:
                return Action.UNCONSECRATED;
            case NOT_PERMITTED:
                return sneaking && held == ItemKind.EMPTY ? Action.PUBLIC_STATUS : Action.NOT_PERMITTED;
            case RECONCILABLE:
                return sneaking && held == ItemKind.EMPTY ? Action.RECONCILE : Action.WRONG_GOD;
            case OTHER_FAITH:
                return sneaking && held == ItemKind.EMPTY ? Action.PUBLIC_STATUS : Action.WRONG_GOD;
            case WORSHIPPER:
            default:
                break;
        }

        if (sneaking) {
            return switch (held) {
                case EMPTY -> Action.STATUS;
                case MATCHING_SIGIL -> Action.RITUAL;
                case OTHER_SIGIL -> Action.WRONG_SIGIL;
                case MATCHING_TOKEN, RIVAL_TOKEN -> Action.CHALLENGE;
                case OTHER_TOKEN -> Action.WRONG_TOKEN;
                case APOSTASY -> Action.FAITH_CHANGE;
                case OFFERABLE -> Action.OFFER_BULK;
                case BLOCK -> Action.PASS;
                case OTHER -> Action.UNKNOWN_ITEM;
            };
        }
        return switch (held) {
            case EMPTY -> praying ? Action.CANCEL_PRAYER : Action.PRAY;
            case MATCHING_SIGIL -> Action.RITUAL_SELECT;
            case OTHER_SIGIL -> Action.WRONG_SIGIL;
            case MATCHING_TOKEN, RIVAL_TOKEN, OTHER_TOKEN -> Action.CHALLENGE_NEEDS_SNEAK;
            case APOSTASY -> Action.FAITH_CHANGE_NEEDS_SNEAK;
            // Anything else is an offering attempt: the evaluation explains a refusal.
            case OFFERABLE, BLOCK, OTHER -> Action.OFFER;
        };
    }
}
