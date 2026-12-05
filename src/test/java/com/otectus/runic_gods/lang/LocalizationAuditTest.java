package com.otectus.runic_gods.lang;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Guards the rule that nothing ships an unresolved translate key: every sound subtitle,
 * advancement string, registered object and hard-coded key in the sources must have an
 * en_us entry. A missing key shows up in game as raw text, which no runtime check catches.
 */
class LocalizationAuditTest {

    private static final Path LANG = Path.of("src/main/resources/assets/runic_gods/lang/en_us.json");
    private static final Path SOUNDS = Path.of("src/main/resources/assets/runic_gods/sounds.json");
    private static final Path ADVANCEMENTS = Path.of("src/main/resources/data/runic_gods/advancements");
    private static final Path SOURCE_ROOT = Path.of("src/main/java");
    private static final Path REGISTRY_ROOT = SOURCE_ROOT.resolve("com/otectus/runic_gods/registry");

    /** Hard-coded keys in the sources; concatenated prefixes and format args are skipped. */
    private static final Pattern SOURCE_KEY = Pattern.compile(
            "\"((?:(?:subtitles|entity|message|advancements|item|block)\\.runic_gods|runic_gods)\\.[a-z0-9_.]+)\"");

    /** {@code runic_gods.}-prefixed literals that are not translation keys. */
    private static final Set<String> NOT_KEYS = Set.of("runic_gods.profile_short", "runic_gods.codex_snapshots",
            "runic_gods.codex_snapshots.world", "runic_gods.visual_acceptance", "runic_gods.visual_acceptance.world",
            "runic_gods.showcase.gods", "runic_gods.showcase.sections");

    private static final Pattern REGISTERED_ID = Pattern.compile("\\b(?:ITEMS|BLOCKS|ENTITIES)\\.register\\(\"([a-z0-9_]+)\"");

    @Test
    void everyRequiredKeyIsTranslated() throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(LANG), "lang file not on the working dir");

        JsonObject lang = JsonParser.parseString(Files.readString(LANG, StandardCharsets.UTF_8))
                .getAsJsonObject();
        Set<String> required = new LinkedHashSet<>();
        required.addAll(subtitleKeys());
        required.addAll(advancementKeys());
        required.addAll(registryKeys());
        required.addAll(sourceKeys());

        assertFalse(required.isEmpty(), "collected no keys - the audit is not reading anything");

        List<String> missing = new ArrayList<>();
        for (String key : required) {
            if (!lang.has(key)) {
                missing.add(key);
            }
        }
        assertTrue(missing.isEmpty(), "missing en_us keys: " + missing);
    }

    /** Keys the sources build at runtime from a fixed family of suffixes. */
    @Test
    void everyRuntimeBuiltKeyIsTranslated() throws IOException {
        Assumptions.assumeTrue(Files.isRegularFile(LANG), "lang file not on the working dir");
        JsonObject lang = JsonParser.parseString(Files.readString(LANG, StandardCharsets.UTF_8))
                .getAsJsonObject();
        Set<String> required = new LinkedHashSet<>();
        for (com.otectus.runic_gods.apostasy.TrialFinale finale : com.otectus.runic_gods.apostasy.TrialFinale.values()) {
            required.add("runic_gods.trial.finale." + finale.key());
            required.add("runic_gods.trial.finale." + finale.key() + ".goal");
        }
        for (String direction : List.of("north", "east", "south", "west", "up", "down")) {
            required.add("runic_gods.trial.direction." + direction);
        }
        for (String point : List.of("n", "ne", "e", "se", "s", "sw", "w", "nw")) {
            required.add("runic_gods.trial.compass." + point);
        }
        for (String reason : List.of("construct_lost", "fled", "edict_broken", "soul_lost", "dimension")) {
            required.add("runic_gods.trial.setback." + reason);
        }
        for (String reason : List.of("god_missing", "phase_missing")) {
            required.add("runic_gods.trial.recovery." + reason);
        }
        for (int phase = 1; phase <= 2; phase++) {
            required.add("runic_gods.trial.phase" + phase + ".start");
        }
        for (var type : com.otectus.runic_gods.effect.effects.TransgressionEffect.TransgressionType.values()) {
            required.add("runic_gods.effect.summary.transgression." + type.name().toLowerCase(java.util.Locale.ROOT));
        }
        for (var condition : com.otectus.runic_gods.effect.effects.ConditionalCombatEffect.Condition.values()) {
            required.add("runic_gods.condition." + condition.name().toLowerCase(java.util.Locale.ROOT));
        }
        for (var trigger : com.otectus.runic_gods.effect.effects.ReactiveEffectsEffect.Trigger.values()) {
            required.add("runic_gods.effect.summary.reactive." + trigger.name().toLowerCase(java.util.Locale.ROOT));
        }
        for (String tier : List.of("none", "initiate", "devout", "exalted", "ascendant")) {
            required.add("runic_gods.tier." + tier);
        }
        for (var tab : com.otectus.runic_gods.status.StatusSnapshot.Tab.values()) {
            required.add("runic_gods.status.tab." + tab.key());
        }
        for (var action : com.otectus.runic_gods.monument.MonumentActionResolver.Action.values()) {
            if (action != com.otectus.runic_gods.monument.MonumentActionResolver.Action.PASS
                    && action != com.otectus.runic_gods.monument.MonumentActionResolver.Action.DEFER) {
                required.add("runic_gods.hint.action." + action.name().toLowerCase(java.util.Locale.ROOT));
            }
        }
        for (var kind : com.otectus.runic_gods.status.Titles.Kind.values()) {
            required.add("runic_gods.title." + kind.key());
        }
        for (String tip : List.of("first_rune", "first_binding", "first_codex")) {
            required.add("runic_gods.tutorial." + tip + ".title");
            required.add("runic_gods.tutorial." + tip + ".body");
        }
        for (var status : com.otectus.runic_gods.apostasy.TrialRecord.Status.values()) {
            required.add("runic_gods.trial.status." + status.key());
        }
        for (var mode : com.otectus.runic_gods.config.RivalryMode.values()) {
            required.add("runic_gods.rivalry.mode." + mode.name().toLowerCase(java.util.Locale.ROOT));
        }
        for (String evidence : List.of("must_be_crafted", "requires_kill_credit", "requires_deathbound")) {
            required.add("runic_gods.status.offering.evidence." + evidence);
        }
        // The codex: its chapters and entries come from codex JSON (CodexContentTest checks every key they
        // name); the server-written pages build these families at runtime.
        for (var profile : com.otectus.runic_gods.config.ProgressionProfile.values()) {
            if (profile != com.otectus.runic_gods.config.ProgressionProfile.AUTO) {
                required.add("runic_gods.codex.gen.world.profile." + profile.name().toLowerCase(java.util.Locale.ROOT));
            }
        }
        for (var mode : com.otectus.runic_gods.config.RivalryMode.values()) {
            if (mode != com.otectus.runic_gods.config.RivalryMode.AUTO) {
                required.add("runic_gods.codex.gen.world.rivalry." + mode.name().toLowerCase(java.util.Locale.ROOT));
            }
        }
        for (var finale : com.otectus.runic_gods.apostasy.TrialFinale.values()) {
            required.add("runic_gods.codex.gen.finale." + finale.key());
        }
        for (String archetype : List.of("melee", "ranged_bow", "ranged_crossbow", "caster")) {
            required.add("runic_gods.codex.gen.archetype." + archetype);
        }
        for (String tower : List.of("land", "ocean", "core", "nether", "end", "sky", "any")) {
            required.add("runic_gods.codex.gen.tower." + tower);
        }
        for (var kind : com.otectus.runic_gods.worldstate.RewardLedger.Kind.values()) {
            required.add("runic_gods.reward.kind." + kind.key());
        }
        for (String topic : List.of("status", "gods", "god", "offerings", "prayer", "trials", "rewards", "codex", "ritual",
                "devotion", "vow", "title", "atone", "faith", "monument")) {
            required.add("runic_gods.command.help." + topic);
        }
        for (String mode : List.of("private", "faith", "party")) {
            required.add("runic_gods.monument.access." + mode);
        }
        for (String severity : List.of("minor", "moderate", "major", "legendary")) {
            required.add("runic_gods.rivalry.omen." + severity);
        }
        for (String kind : List.of("omen", "faith_test", "trial", "curse", "manifestation")) {
            required.add("runic_gods.rivalry.prefix." + kind);
        }
        List<String> missing = required.stream().filter(key -> !lang.has(key)).toList();
        assertTrue(missing.isEmpty(), "missing runtime-built en_us keys: " + missing);
    }

    /** (a) Every subtitle declared in sounds.json. */
    private Set<String> subtitleKeys() throws IOException {
        Set<String> keys = new LinkedHashSet<>();
        if (!Files.isRegularFile(SOUNDS)) return keys;
        JsonObject sounds = JsonParser.parseString(Files.readString(SOUNDS, StandardCharsets.UTF_8))
                .getAsJsonObject();
        for (String event : sounds.keySet()) {
            JsonElement subtitle = sounds.getAsJsonObject(event).get("subtitle");
            if (subtitle != null) {
                keys.add(subtitle.getAsString());
            }
        }
        return keys;
    }

    /** (b) Every title/description translate key in the advancement JSON. */
    private Set<String> advancementKeys() throws IOException {
        Set<String> keys = new LinkedHashSet<>();
        if (!Files.isDirectory(ADVANCEMENTS)) return keys;
        try (Stream<Path> files = Files.walk(ADVANCEMENTS)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))
                        .getAsJsonObject();
                JsonObject display = json.getAsJsonObject("display");
                if (display == null) continue;
                for (String field : List.of("title", "description")) {
                    JsonElement value = display.get(field);
                    if (value != null && value.isJsonObject()) {
                        JsonElement translate = value.getAsJsonObject().get("translate");
                        if (translate != null) {
                            keys.add(translate.getAsString());
                        }
                    }
                }
            }
        }
        return keys;
    }

    /** (c) The implicit name key of every registered item, block and entity. */
    private Set<String> registryKeys() throws IOException {
        Set<String> keys = new LinkedHashSet<>();
        Set<String> blockIds = registeredIds("ModBlocks.java");
        for (String id : blockIds) {
            keys.add("block.runic_gods." + id);
        }
        for (String id : registeredIds("ModItems.java")) {
            // A BlockItem inherits the block's description id, so it needs no item key.
            if (!blockIds.contains(id)) {
                keys.add("item.runic_gods." + id);
            }
        }
        for (String id : registeredIds("ModEntities.java")) {
            keys.add("entity.runic_gods." + id);
        }
        return keys;
    }

    private Set<String> registeredIds(String registryFile) throws IOException {
        Set<String> ids = new LinkedHashSet<>();
        Path file = REGISTRY_ROOT.resolve(registryFile);
        if (!Files.isRegularFile(file)) return ids;
        Matcher matcher = REGISTERED_ID.matcher(Files.readString(file, StandardCharsets.UTF_8));
        while (matcher.find()) {
            ids.add(matcher.group(1));
        }
        return ids;
    }

    /** (d) Keys written as string literals anywhere in the main sources. */
    private Set<String> sourceKeys() throws IOException {
        Set<String> keys = new LinkedHashSet<>();
        if (!Files.isDirectory(SOURCE_ROOT)) return keys;
        try (Stream<Path> files = Files.walk(SOURCE_ROOT)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String source = Files.readString(file, StandardCharsets.UTF_8);
                Matcher matcher = SOURCE_KEY.matcher(source);
                while (matcher.find()) {
                    String key = matcher.group(1);
                    // A trailing dot or a neighbouring '+' means the key is built at runtime.
                    if (key.endsWith(".") || NOT_KEYS.contains(key)) continue;
                    if (isConcatenated(source, matcher.start(), matcher.end())) continue;
                    keys.add(key);
                }
            }
        }
        return keys;
    }

    private static boolean isConcatenated(String source, int start, int end) {
        for (int i = start - 1; i >= 0; i--) {
            char c = source.charAt(i);
            if (c == '+') return true;
            if (!Character.isWhitespace(c)) break;
        }
        for (int i = end; i < source.length(); i++) {
            char c = source.charAt(i);
            if (c == '+') return true;
            if (!Character.isWhitespace(c)) break;
        }
        return false;
    }
}
