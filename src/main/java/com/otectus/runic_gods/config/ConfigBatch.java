package com.otectus.runic_gods.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.Config;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Sets several config values with one write of their file.
 *
 * <p>Each {@link ForgeConfigSpec.ConfigValue#set} saves the whole file, and Forge
 * reloads a changed file on its watcher thread. When values are set in a burst,
 * a reload prompted by one write can land between two sets, put the file's
 * older contents back in memory, and the next set then saves that older value:
 * a reset that quietly misses a setting. Here the values go into their loaded
 * sections directly, which saves nothing, and the file is written once, then
 * read back to confirm.
 */
public final class ConfigBatch {

    private static final int ATTEMPTS = 3;

    private ConfigBatch() {
    }

    public static <T> void set(ForgeConfigSpec spec, ForgeConfigSpec.ConfigValue<T> value, T next) {
        apply(spec, Map.of(value, next));
    }

    public static void apply(ForgeConfigSpec spec, Map<? extends ForgeConfigSpec.ConfigValue<?>, ?> values) {
        ModConfig config = find(spec);
        CommentedConfig data = config == null ? null : config.getConfigData();
        if (data == null) {
            // Not loaded from a file (early or in tests): the plain path has nothing to race.
            values.forEach(ConfigBatch::setPlain);
            return;
        }
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            values.forEach((value, next) -> {
                List<String> path = value.getPath();
                Object section = path.size() > 1 ? data.get(path.subList(0, path.size() - 1)) : null;
                if (section instanceof Config sub) {
                    sub.set(path.get(path.size() - 1), next);
                } else {
                    data.set(path, next);
                }
            });
            spec.afterReload();
            config.save();
            if (values.entrySet().stream().allMatch(e -> Objects.equals(e.getKey().get(), e.getValue()))) {
                return;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> void setPlain(ForgeConfigSpec.ConfigValue<T> value, Object next) {
        value.set((T) next);
    }

    private static ModConfig find(ForgeConfigSpec spec) {
        for (var configs : ConfigTracker.INSTANCE.configSets().values()) {
            for (ModConfig config : configs) {
                if (config.getSpec() == spec) return config;
            }
        }
        return null;
    }
}
