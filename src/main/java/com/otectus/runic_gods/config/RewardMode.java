package com.otectus.runic_gods.config;

/** How unique boss rewards are distributed among the eligible victors. */
public enum RewardMode {
    /** Every eligible victor rolls and keeps their own sigil, weapon and pity. */
    PERSONAL,
    /** One weapon roll per victory, pity tracked per player who could have received it. */
    SHARED
}
