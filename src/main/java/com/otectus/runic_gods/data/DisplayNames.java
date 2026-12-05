package com.otectus.runic_gods.data;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.util.RunicIds;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * How a god's name reaches a player, on either side.
 *
 * The {@code god.<namespace>.<path>} lang key is tried first so a resource pack
 * can rename a god; the synchronized display name is the fallback a datapack
 * god without a lang entry still gets. Nothing here reads the server's data
 * manager, which a dedicated-server client never populates.
 */
public final class DisplayNames {

    private DisplayNames() {
    }

    public static Component god(@Nullable ResourceLocation godId) {
        if (godId == null) {
            return Component.literal("?");
        }
        String fallback = DisplaySnapshot.current().displayName(godId);
        return Component.translatableWithFallback("god." + godId.getNamespace() + "." + godId.getPath(),
                fallback != null ? fallback : godId.getPath());
    }

    public static Component god(@Nullable String godId) {
        if (godId == null || godId.isEmpty()) {
            return Component.literal("?");
        }
        return god(RunicIds.tryResolve(godId, RunicGodsMod.MODID).orElse(null));
    }
}
