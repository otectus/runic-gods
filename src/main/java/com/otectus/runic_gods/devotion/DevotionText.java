package com.otectus.runic_gods.devotion;

import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * Player-facing names for objectives and vows. A pack may write a literal
 * {@code name}/{@code description}; otherwise the translation key derived from
 * the god and the objective id is used, so the built-ins localize.
 */
public final class DevotionText {

    private DevotionText() {
    }

    public static Component name(ObjectiveSpec spec) {
        return spec.name() != null ? Component.literal(spec.name())
                : Component.translatable(spec.translationKey() + ".name");
    }

    public static Component description(ObjectiveSpec spec) {
        return spec.description() != null ? Component.literal(spec.description())
                : Component.translatable(spec.translationKey() + ".desc");
    }

    public static Component name(VowSpec spec) {
        return spec.name() != null ? Component.literal(spec.name())
                : Component.translatable(spec.translationKey() + ".name");
    }

    public static Component description(VowSpec spec) {
        return spec.description() != null ? Component.literal(spec.description())
                : Component.translatable(spec.translationKey() + ".desc");
    }

    public static Component god(@Nullable String godId) {
        if (godId == null) {
            return Component.literal("?");
        }
        GodDefinition god = RunicIds.tryResolve(godId, "runic_gods")
                .map(id -> RunicGodsDataManager.getGods().get(id)).orElse(null);
        return god == null ? Component.literal(godId) : Component.literal(god.displayName());
    }
}
