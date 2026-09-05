package com.otectus.runic_gods.data.validation;

import net.minecraft.resources.ResourceLocation;

/**
 * One finding from {@link GodDefinitionValidator}: which god, which field, and
 * what is wrong with it. {@link #format()} is the exact wire format used by the
 * load-time log lines and by {@code /runic_gods validate}.
 */
public record Diagnostic(Level level, ResourceLocation godId, String field, String message) {

    /** Severity. An {@code ERROR} rejects the god under strict validation; a {@code WARN} never does. */
    public enum Level {
        ERROR,
        WARN
    }

    public static Diagnostic error(ResourceLocation godId, String field, String message) {
        return new Diagnostic(Level.ERROR, godId, field, message);
    }

    public static Diagnostic warn(ResourceLocation godId, String field, String message) {
        return new Diagnostic(Level.WARN, godId, field, message);
    }

    public boolean isError() {
        return level == Level.ERROR;
    }

    /** e.g. {@code runic_gods data: [ERROR] runic_gods:aurex | boss.weapon_id | references missing item ...} */
    public String format() {
        return "runic_gods data: [" + level + "] " + godId + " | " + field + " | " + message;
    }
}
