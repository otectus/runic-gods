package com.otectus.runic_gods.util;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Which patron mark a bound rune, sigil or challenge token shows: the eight
 * built-in gods' own glyphs, and the shared divine rune for any other god. The
 * mark is chosen by an item model predicate, so a bound item's identity reads
 * from its shape before its colour; the client tints it in the god's colour.
 */
public final class PatronMarks {

    /** The model predicate, {@code runic_gods:patron}. */
    public static final ResourceLocation PROPERTY = ResourceLocation.fromNamespaceAndPath(RunicGodsMod.MODID, "patron");
    /** Built-in gods in predicate order; models list their overrides in the same order. */
    public static final List<String> BUILT_IN = List.of(
            "aurex", "chronyx", "khelr", "meridian", "mortyss", "nyxara", "umbriel", "viren");
    /** The mark of every god without one of its own. */
    public static final String OTHER = "other";

    private PatronMarks() {
    }

    /** The predicate value: 0 unbound, 0.1 to 0.8 for the built-in gods in order, 0.9 for any other god. */
    public static float predicate(@Nullable ResourceLocation godId) {
        if (godId == null) {
            return 0f;
        }
        int index = RunicGodsMod.MODID.equals(godId.getNamespace()) ? BUILT_IN.indexOf(godId.getPath()) : -1;
        return index >= 0 ? (index + 1) / 10f : (BUILT_IN.size() + 1) / 10f;
    }

    /** The mark's name - a built-in god's path or {@link #OTHER} - or null when unbound. */
    @Nullable
    public static String mark(@Nullable ResourceLocation godId) {
        if (godId == null) {
            return null;
        }
        int index = RunicGodsMod.MODID.equals(godId.getNamespace()) ? BUILT_IN.indexOf(godId.getPath()) : -1;
        return index >= 0 ? BUILT_IN.get(index) : OTHER;
    }
}
