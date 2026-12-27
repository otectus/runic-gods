package com.otectus.runic_gods.registry;

import com.mojang.serialization.Codec;
import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Custom item data components for Runic Gods on NeoForge 1.21.1.
 */
public final class ModDataComponents {

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, RunicGodsMod.MODID);

    /** Bound deity identifier on runes, sigils, and challenge tokens (e.g. {@code "runic_gods:aurex"}). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> GOD_ID =
            DATA_COMPONENTS.registerComponentType("god_id", builder -> builder
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Source deity recorded on dropped Runic Fragments. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> SOURCE_GOD =
            DATA_COMPONENTS.registerComponentType("source_god", builder -> builder
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Per-stack divine weapon ability cooldown expiry tick (mirrors player-owned cooldowns). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> ABILITY_COOLDOWN =
            DATA_COMPONENTS.registerComponentType("ability_cooldown", builder -> builder
                    .persistent(Codec.LONG)
                    .networkSynchronized(ByteBufCodecs.VAR_LONG));

    /** Immutable map of temporary divine weapon flags (e.g. Sanguine Pact expiry). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CustomData>> DIVINE_FLAGS =
            DATA_COMPONENTS.registerComponentType("divine_flags", builder -> builder
                    .persistent(CustomData.CODEC)
                    .networkSynchronized(CustomData.STREAM_CODEC));

    /** Target Sacred Site kind on Sanctuary Scrolls (SHRINE / TEMPLE). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> SITE_KIND =
            DATA_COMPONENTS.registerComponentType("site_kind", builder -> builder
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Bound Religious Order identifier on Order Insignia items. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> ORDER_ID =
            DATA_COMPONENTS.registerComponentType("order_id", builder -> builder
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Mirrored active attunement tier (1..3) on divine weapons for tooltip display. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ATTUNED_TIER =
            DATA_COMPONENTS.registerComponentType("attuned_tier", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    /** Mirrored attunement deity id on divine weapons. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> ATTUNED_GOD =
            DATA_COMPONENTS.registerComponentType("attuned_god", builder -> builder
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Next Entropy Blade outcome key synced to the stack for live tooltips. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> ENTROPY_NEXT =
            DATA_COMPONENTS.registerComponentType("entropy_next", builder -> builder
                    .persistent(Codec.STRING)
                    .networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** Hit counter for Chrono Rapier's Temporal Stagger (every 3rd strike). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CHRONO_HITS =
            DATA_COMPONENTS.registerComponentType("chrono_hits", builder -> builder
                    .persistent(Codec.INT)
                    .networkSynchronized(ByteBufCodecs.VAR_INT));

    private ModDataComponents() {
    }
}
