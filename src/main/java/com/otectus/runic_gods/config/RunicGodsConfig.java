package com.otectus.runic_gods.config;

import com.otectus.runic_gods.client.ParticleBudget;
import net.minecraftforge.common.ForgeConfigSpec;

public final class RunicGodsConfig {
    public static final ForgeConfigSpec COMMON_SPEC;
    public static final ForgeConfigSpec SERVER_SPEC;
    public static final ForgeConfigSpec CLIENT_SPEC;

    public static final Common COMMON;
    public static final Server SERVER;
    public static final Client CLIENT;

    static {
        var commonBuilder = new ForgeConfigSpec.Builder();
        COMMON = new Common(commonBuilder);
        COMMON_SPEC = commonBuilder.build();

        var serverBuilder = new ForgeConfigSpec.Builder();
        SERVER = new Server(serverBuilder);
        SERVER_SPEC = serverBuilder.build();

        var clientBuilder = new ForgeConfigSpec.Builder();
        CLIENT = new Client(clientBuilder);
        CLIENT_SPEC = clientBuilder.build();
    }

    private RunicGodsConfig() {
    }

    public static final class Common {
        // --- Divinity ---
        public final ForgeConfigSpec.BooleanValue allowApostasy;
        public final ForgeConfigSpec.IntValue apostasyCooldownDays;

        // --- Worship ---
        public final ForgeConfigSpec.BooleanValue favorDecayPausedWhilePraying;
        public final ForgeConfigSpec.IntValue prayerReconcileIntervalTicks;

        // --- Rivalry ---
        public final ForgeConfigSpec.DoubleValue primaryRivalPressureMultiplier;
        public final ForgeConfigSpec.DoubleValue secondaryRivalPressureMultiplier;
        public final ForgeConfigSpec.BooleanValue rivalPressureEnabled;

        // --- Monument ---
        public final ForgeConfigSpec.BooleanValue allowMonumentBreaking;

        // --- Difficulty ---
        public final ForgeConfigSpec.DoubleValue bossDifficultyMultiplier;
        public final ForgeConfigSpec.DoubleValue bossSpawnTriggerRange;
        public final ForgeConfigSpec.BooleanValue bossSpawnAnimationEnabled;

        // --- VFX ---
        public final ForgeConfigSpec.BooleanValue bossScreenEffectsEnabled;
        public final ForgeConfigSpec.BooleanValue worshipVfxEnabled;
        public final ForgeConfigSpec.BooleanValue monumentAmbientParticles;
        public final ForgeConfigSpec.BooleanValue playerAnimationsEnabled;
        public final ForgeConfigSpec.BooleanValue bossAmbientParticlesEnabled;

        // --- Boss ---
        public final ForgeConfigSpec.BooleanValue bossesEnabled;
        public final ForgeConfigSpec.DoubleValue bossRespawnDelayMultiplier;
        public final ForgeConfigSpec.BooleanValue sigilSummonEnabled;

        // --- BABT Integration ---
        public final ForgeConfigSpec.BooleanValue babtIntegrationEnabled;
        public final ForgeConfigSpec.DoubleValue babtWildcardChance;

        // --- Loot ---
        public final ForgeConfigSpec.DoubleValue dropIronsScrollChance;

        // --- Locator ---
        public final ForgeConfigSpec.IntValue locatorCooldownTicks;
        public final ForgeConfigSpec.BooleanValue locatorCraftingEnabled;

        // --- Scaling ---
        public final ForgeConfigSpec.BooleanValue multiplayerScalingEnabled;
        public final ForgeConfigSpec.DoubleValue scalingHealthCoefficient;
        public final ForgeConfigSpec.DoubleValue scalingHealthExponent;
        public final ForgeConfigSpec.DoubleValue scalingDamageCoefficient;

        // --- Debug ---
        public final ForgeConfigSpec.BooleanValue debugBossSpawning;
        public final ForgeConfigSpec.BooleanValue telemetryCsvEnabled;
        public final ForgeConfigSpec.BooleanValue debugModCompat;

        // --- Data ---
        public final ForgeConfigSpec.BooleanValue strictDataValidation;

        private Common(ForgeConfigSpec.Builder builder) {
            builder.push("divinity");
            allowApostasy = builder.define("allowApostasy", true);
            apostasyCooldownDays = builder.defineInRange("apostasyCooldownDays", 21, 0, 3650);
            builder.pop();

            builder.push("worship");
            favorDecayPausedWhilePraying = builder.define("favorDecayPausedWhilePraying", true);
            builder.comment("How often the server sends a prayer progress reconcile packet.",
                            "The client interpolates the bar between reconciles, so 20 (one per second) is plenty.");
            prayerReconcileIntervalTicks = builder.defineInRange("prayerReconcileIntervalTicks", 20, 1, 200);
            builder.pop();

            builder.push("rivalry");
            builder.comment("Master toggle for rival pressure. When false all gods report zero pressure.");
            rivalPressureEnabled = builder.define("rivalPressureEnabled", true);
            builder.comment("Multipliers applied to the primary and secondary rival pressure derived from god JSON.");
            primaryRivalPressureMultiplier = builder.defineInRange("primaryRivalPressureMultiplier", 1.0, 0.0, 100.0);
            secondaryRivalPressureMultiplier = builder.defineInRange("secondaryRivalPressureMultiplier", 0.5, 0.0, 100.0);
            builder.pop();

            builder.push("monument");
            builder.comment("When false, monument blocks cannot be broken except by creative or operator players.");
            allowMonumentBreaking = builder.define("allowMonumentBreaking", false);
            builder.pop();

            builder.push("difficulty");
            builder.comment("Global multiplier applied to boss HP and damage on top of per-god JSON values.",
                            "0.5 = Easy, 1.0 = Normal, 1.5 = Hard, 2.0 = Nightmare.");
            bossDifficultyMultiplier = builder.defineInRange("bossDifficultyMultiplier", 1.0, 0.1, 5.0);
            builder.comment("Distance in blocks a player must be from the altar center to trigger boss spawn.");
            bossSpawnTriggerRange = builder.defineInRange("bossSpawnTriggerRange", 8.0, 4.0, 32.0);
            builder.comment("Whether to play the dramatic rising-from-ground spawn animation.",
                            "Disable for faster spawns or if experiencing performance issues.");
            bossSpawnAnimationEnabled = builder.define("bossSpawnAnimationEnabled", true);
            builder.pop();

            builder.push("vfx");
            builder.comment("Enable camera shake and screen vignette effects during boss fights.",
                            "Disable if these effects cause discomfort.");
            bossScreenEffectsEnabled = builder.define("bossScreenEffectsEnabled", true);
            builder.comment("Enable particle effects for worship actions (prayer, offerings, binding, tier-ups).",
                            "Disable for reduced visual noise or performance.");
            worshipVfxEnabled = builder.define("worshipVfxEnabled", true);
            builder.comment("Enable ambient particles around monument blocks.",
                            "Monuments emit gentle domain-themed particles when placed.");
            monumentAmbientParticles = builder.define("monumentAmbientParticles", true);
            builder.comment("Enable player body animations during rituals (requires playerAnimator mod).",
                            "Disable if animations conflict with other mods or cause issues.");
            playerAnimationsEnabled = builder.define("playerAnimationsEnabled", true);
            builder.comment("Enable ambient floating particles around god bosses.",
                            "Each school of magic has unique particle effects.");
            bossAmbientParticlesEnabled = builder.define("bossAmbientParticlesEnabled", true);
            builder.pop();

            builder.push("boss");
            builder.comment("Master toggle for the boss encounter system.");
            bossesEnabled = builder.define("enabled", true);
            builder.comment("Multiplies each god's JSON respawn_delay_ticks. 0.5 = twice as fast, 2.0 = twice as slow.");
            bossRespawnDelayMultiplier = builder.defineInRange("respawnDelayMultiplier", 1.0, 0.0, 100.0);
            builder.comment("Allow a deity sigil to call a rematch at that god's tower once the boss is dead.");
            sigilSummonEnabled = builder.define("sigilSummonEnabled", true);
            builder.pop();

            builder.push("babtIntegration");
            builder.comment("Master switch for BrassAmber Battletowers integration. When true, god bosses replace BABT golems at tower tops. When false, BABT runs unmodified.");
            babtIntegrationEnabled = builder.define("enabled", true);
            builder.comment("Probability (0.0-1.0) of bypassing the biome mapping and rolling uniformly from all 8 gods. Higher = more variety per tower.");
            babtWildcardChance = builder.defineInRange("wildcardChance", 0.10, 0.0, 1.0);
            builder.pop();

            builder.push("loot");
            builder.comment("Drop chances for compat mod items. Only used if the respective mod is loaded.");
            dropIronsScrollChance = builder.defineInRange("ironsSpellsScrollDropChance", 0.15, 0.0, 1.0);
            builder.pop();

            builder.push("locator");
            locatorCooldownTicks = builder.defineInRange("cooldownTicks", 100, 0, 72000);
            builder.comment("When false, the eight locator recipes are removed from the recipe book.");
            locatorCraftingEnabled = builder.define("craftingEnabled", true);
            builder.pop();

            builder.push("scaling");
            builder.comment("Party scaling for boss encounters: H_n = H_1 * (1 + coefficient * (n-1)^exponent).",
                            "Health grows faster than damage on purpose, so a party lengthens the fight",
                            "far more than it sharpens it.");
            multiplayerScalingEnabled = builder.define("multiplayerScalingEnabled", true);
            scalingHealthCoefficient = builder.defineInRange("healthCoefficient", 0.55, 0.0, 5.0);
            scalingHealthExponent = builder.defineInRange("exponent", 0.75, 0.1, 2.0);
            scalingDamageCoefficient = builder.defineInRange("damageCoefficient", 0.15, 0.0, 5.0);
            builder.pop();

            builder.push("debug");
            debugBossSpawning = builder.define("debugBossSpawning", false);
            builder.comment("Append one CSV row per boss encounter to runic_gods/telemetry/encounters.csv.",
                            "Rows are anonymous - no player names or UUIDs are recorded.");
            telemetryCsvEnabled = builder.define("telemetryCsvEnabled", false);
            builder.comment("Log mod compatibility detection results at INFO instead of DEBUG.");
            debugModCompat = builder.define("debugModCompat", false);
            builder.pop();

            builder.push("data");
            builder.comment("When true, god definitions that fail load-time validation are rejected "
                    + "rather than loaded in a degraded state.");
            strictDataValidation = builder.define("strictDataValidation", true);
            builder.pop();
        }
    }

    public static final class Client {
        public final ForgeConfigSpec.EnumValue<ParticleBudget.Tier> particleTier;

        private Client(ForgeConfigSpec.Builder builder) {
            builder.push("vfx");
            builder.comment("Budget for client-side cosmetic particles.",
                            "FULL = every particle, REDUCED = about 45%, MINIMAL = none.",
                            "Server-sent attack telegraphs are never scaled by this.");
            particleTier = builder.defineEnum("particleTier", ParticleBudget.Tier.FULL);
            builder.pop();
        }
    }

    public static final class Server {
        public final ForgeConfigSpec.BooleanValue enableHud;
        public final ForgeConfigSpec.BooleanValue enableApostasyTrials;

        private Server(ForgeConfigSpec.Builder builder) {
            builder.push("ui");
            enableHud = builder.define("enableHud", true);
            builder.pop();

            builder.push("apostasy");
            enableApostasyTrials = builder.define("enableApostasyTrials", true);
            builder.pop();
        }
    }
}
