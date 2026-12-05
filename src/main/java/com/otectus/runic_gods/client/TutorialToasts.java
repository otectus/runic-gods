package com.otectus.runic_gods.client;

import com.otectus.runic_gods.config.RunicGodsConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One-time tutorial toasts: shown once per installation, remembered in the
 * client config, and never at all when the player turns them off. They name
 * the keys the player bound, not the defaults.
 */
@OnlyIn(Dist.CLIENT)
public final class TutorialToasts {

    public enum Tip {
        FIRST_RUNE, FIRST_BINDING, FIRST_CODEX;

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final SystemToast.SystemToastIds ID = SystemToast.SystemToastIds.TUTORIAL_HINT;

    private TutorialToasts() {
    }

    public static void show(Tip tip) {
        try {
            if (!RunicGodsConfig.CLIENT.tutorialToasts.get()) return;
            List<? extends String> shown = RunicGodsConfig.CLIENT.shownTutorials.get();
            if (shown.contains(tip.key())) return;
            List<String> updated = new ArrayList<>(shown);
            updated.add(tip.key());
            RunicGodsConfig.CLIENT.shownTutorials.set(updated);
        } catch (RuntimeException e) {
            return;
        }
        Minecraft.getInstance().getToasts().addToast(SystemToast.multiline(Minecraft.getInstance(), ID,
                Component.translatable("runic_gods.tutorial." + tip.key() + ".title"), body(tip)));
    }

    /** The tip's text, naming the keys the player actually bound - and the status key once it has one. */
    private static Component body(Tip tip) {
        var options = Minecraft.getInstance().options;
        Component use = options.keyUse.getTranslatedKeyMessage();
        Component sneak = options.keyShift.getTranslatedKeyMessage();
        return switch (tip) {
            case FIRST_RUNE -> Component.translatable("runic_gods.tutorial.first_rune.body", use);
            case FIRST_BINDING -> ClientKeys.STATUS.isUnbound()
                    ? Component.translatable("runic_gods.tutorial.first_binding.body", use, sneak)
                    : Component.translatable("runic_gods.tutorial.first_binding.body.key", use, sneak,
                    ClientKeys.STATUS.getTranslatedKeyMessage());
            case FIRST_CODEX -> Component.translatable("runic_gods.tutorial.first_codex.body");
        };
    }
}
