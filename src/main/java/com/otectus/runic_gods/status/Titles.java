package com.otectus.runic_gods.status;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.devotion.DevotionText;
import com.otectus.runic_gods.devotion.Mastery;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Titles: horizontal recognition earned through mastery, never stats. A title
 * id is {@code <god id>/<kind>}; it is earned once and kept, whatever happens
 * to favor afterwards, because mastery is.
 */
public final class Titles {

    /** What earns each kind of title. */
    public enum Kind {
        ASCENDANT, AVATAR_BREAKER, FLAWLESS, DEVOTED, VOWKEEPER;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        boolean earned(Mastery mastery) {
            return switch (this) {
                case ASCENDANT -> mastery.feat();
                case AVATAR_BREAKER -> mastery.avatarVictories() >= 1;
                case FLAWLESS -> mastery.flawlessVictories() >= 1;
                case DEVOTED -> mastery.totalObjectives() >= 10;
                case VOWKEEPER -> mastery.vowsKept() >= 3;
            };
        }
    }

    private Titles() {
    }

    public static String id(String godId, Kind kind) {
        return godId + "/" + kind.key();
    }

    /** Every title this player has earned, across every god they have mastery with. */
    public static List<String> earned(PlayerDivinityData data) {
        List<String> titles = new ArrayList<>();
        for (Map.Entry<String, Mastery> entry : data.getDevotion().allMastery().entrySet()) {
            for (Kind kind : Kind.values()) {
                if (kind.earned(entry.getValue())) {
                    titles.add(id(entry.getKey(), kind));
                }
            }
        }
        return titles;
    }

    public static boolean has(PlayerDivinityData data, String titleId) {
        return earned(data).contains(titleId);
    }

    /** "Ascendant of Aurex" and the like; an unreadable id shows as itself. */
    public static Component name(@Nullable String titleId) {
        if (titleId == null) {
            return Component.literal("?");
        }
        int slash = titleId.lastIndexOf('/');
        Kind kind = null;
        if (slash > 0) {
            for (Kind candidate : Kind.values()) {
                if (candidate.key().equals(titleId.substring(slash + 1))) kind = candidate;
            }
        }
        if (kind == null) {
            return Component.literal(titleId);
        }
        return Component.translatable("runic_gods.title." + kind.key(), DevotionText.god(titleId.substring(0, slash)));
    }

    /** Sets or clears the shown title. @return false when the title is not earned */
    public static boolean choose(PlayerDivinityData data, @Nullable String titleId) {
        if (titleId == null) {
            data.getDevotion().setTitle(null);
            return true;
        }
        if (!has(data, titleId)) {
            return false;
        }
        data.getDevotion().setTitle(titleId);
        RunicGodsMod.LOGGER.debug("Title chosen: {}", titleId);
        return true;
    }
}
