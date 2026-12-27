package com.otectus.runic_gods.config;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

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
        public final ForgeConfigSpec.IntValue favorOfflineCatchUpHours;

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
        public final ForgeConfigSpec.IntValue maxArenasPerGod;
        public final ForgeConfigSpec.IntValue resetAfterSeconds;

        // --- BABT Integration ---
        public final ForgeConfigSpec.BooleanValue babtIntegrationEnabled;
        public final ForgeConfigSpec.BooleanValue babtCollapseConqueredTowers;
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

        // --- Ecosystem Integrations ---
        public final ForgeConfigSpec.BooleanValue mcaIntegrationEnabled;
        public final ForgeConfigSpec.BooleanValue townsteadIntegrationEnabled;
        public final ForgeConfigSpec.BooleanValue ecosystemIntegrationEnabled;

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
            builder.comment("Most decay a single settlement may charge, in hours.",
                            "Caps the catch-up a player takes after a long absence; time beyond the cap is forgiven.");
            favorOfflineCatchUpHours = builder.defineInRange("favorOfflineCatchUpHours", 72, 0, 8760);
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
            builder.comment("How many Battletowers one god may claim. 1 keeps the 0.2 one-tower-per-god world;",
                            "0 lets every tower a god is rolled for host that god. Challenge Rite arenas never count.");
            maxArenasPerGod = builder.defineInRange("maxArenasPerGod", 1, 0, 64);
            builder.comment("After every player has left or fallen, an avatar waits this many seconds and then resets:",
                            "full health, first phase, contributions forgotten. A Challenge Rite avatar departs instead",
                            "and its token is returned to the summoner.");
            resetAfterSeconds = builder.defineInRange("resetAfterSeconds", 120, 10, 3600);
            builder.pop();

            builder.push("babtIntegration");
            builder.comment("Master switch for BrassAmber Battletowers integration. When true, god bosses replace BABT golems at tower tops. When false, BABT runs unmodified.");
            babtIntegrationEnabled = builder.define("enabled", true);
            builder.comment("Probability (0.0-1.0) of bypassing the biome mapping and rolling uniformly from the gods still able to claim a tower. Higher = more variety per tower.");
            babtWildcardChance = builder.defineInRange("wildcardChance", 0.10, 0.0, 1.0);
            builder.comment("Defeating the avatar that holds a tower tells the tower its guardian is dead, as the golem's",
                            "death would: its golem chest unlocks and fills, and the golem's own drop (the guardian eye",
                            "the next tower's monolith asks for) is rolled. When true, BABT then brings the tower down as",
                            "usual and the god gives the tower up, free to claim another. When false the tower stands",
                            "and its avatar returns there after its respawn delay, as in 0.3.0.");
            babtCollapseConqueredTowers = builder.define("collapseConqueredTowers", true);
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

            builder.push("integrations");
            builder.comment("Optional MCA ecosystem add-on integrations (Conversations, Quests, Reputation, Kingdoms, Crime, Activities).");
            mcaIntegrationEnabled = builder.define("mcaIntegrationEnabled", true);
            builder.comment("Optional Townstead village patronage and chronicle integration.");
            townsteadIntegrationEnabled = builder.define("townsteadIntegrationEnabled", true);
            builder.comment("Optional Runic Suite, RPGLore, MagicNPCs, Ars 'n Spells, and Immersive integrations.");
            ecosystemIntegrationEnabled = builder.define("ecosystemIntegrationEnabled", true);
            builder.pop();
        }
    }

    public static final class Client {
        public final ForgeConfigSpec.BooleanValue enableHud;
        public final ForgeConfigSpec.BooleanValue hudFavor;
        public final ForgeConfigSpec.BooleanValue hudPrayer;
        public final ForgeConfigSpec.BooleanValue hudCurse;
        public final ForgeConfigSpec.BooleanValue hudTrial;
        public final ForgeConfigSpec.BooleanValue hudBoss;
        public final ForgeConfigSpec.EnumValue<HudAnchor> hudAnchor;
        public final ForgeConfigSpec.IntValue hudOffsetX;
        public final ForgeConfigSpec.IntValue hudOffsetY;
        public final ForgeConfigSpec.DoubleValue hudScale;
        public final ForgeConfigSpec.DoubleValue hudBackgroundOpacity;
        public final ForgeConfigSpec.IntValue prayerOffsetX;
        public final ForgeConfigSpec.IntValue prayerOffsetY;
        public final ForgeConfigSpec.IntValue hintOffsetX;
        public final ForgeConfigSpec.IntValue hintOffsetY;
        public final ForgeConfigSpec.BooleanValue codexAutoCycle;
        public final ForgeConfigSpec.EnumValue<CodexLayoutMode> codexLayout;
        public final ForgeConfigSpec.BooleanValue codexLargeText;
        public final ForgeConfigSpec.IntValue codexLineSpacing;
        public final ForgeConfigSpec.BooleanValue monumentHints;
        public final ForgeConfigSpec.BooleanValue tutorialToasts;
        public final ForgeConfigSpec.ConfigValue<List<? extends String>> shownTutorials;
        public final ForgeConfigSpec.BooleanValue monumentHalo;
        public final ForgeConfigSpec.EnumValue<ParticleTier> particleTier;
        public final ForgeConfigSpec.BooleanValue trailsEnabled;
        public final ForgeConfigSpec.BooleanValue distortionEnabled;
        public final ForgeConfigSpec.BooleanValue flashesEnabled;
        public final ForgeConfigSpec.BooleanValue screenShakeEnabled;
        public final ForgeConfigSpec.BooleanValue vignetteEnabled;
        public final ForgeConfigSpec.BooleanValue ambientEffectsEnabled;
        public final ForgeConfigSpec.BooleanValue persistentArenaEffectsEnabled;
        public final ForgeConfigSpec.BooleanValue lodestoneParticlesEnabled;
        public final ForgeConfigSpec.IntValue maxParticlesPerTick;
        public final ForgeConfigSpec.IntValue maxEncounterParticlesPerTick;
        public final ForgeConfigSpec.IntValue vfxDistance;
        public final ForgeConfigSpec.DoubleValue emissiveIntensity;
        public final ForgeConfigSpec.BooleanValue playerAnimations;

        private Client(ForgeConfigSpec.Builder builder) {
            builder.push("ui");
            builder.comment("Draw this mod's HUD overlays at all. Read only by the client that draws them.");
            enableHud = builder.define("enableHud", true);
            builder.comment("The divine panel's patron, tier and favor bar.");
            hudFavor = builder.define("hudFavor", true);
            builder.comment("Prayer readiness in the divine panel and the prayer progress bar; independent of hudFavor.");
            hudPrayer = builder.define("hudPrayer", true);
            builder.comment("The curse timer, and scars with their atonement progress.");
            hudCurse = builder.define("hudCurse", true);
            builder.comment("The departure trial's phase and timer.");
            hudTrial = builder.define("hudTrial", true);
            builder.comment("This mod's boss-fight screen effects: the edge tint at phase changes.",
                            "Vanilla boss health bars and world-space danger outlines are not affected.");
            hudBoss = builder.define("hudBoss", true);
            builder.comment("Where the divine panel sits, and how far from that corner (in scaled pixels).");
            hudAnchor = builder.defineEnum("hudAnchor", HudAnchor.TOP_LEFT);
            hudOffsetX = builder.defineInRange("hudOffsetX", 4, 0, 2000);
            hudOffsetY = builder.defineInRange("hudOffsetY", 4, 0, 2000);
            builder.comment("Size of the divine panel relative to the GUI scale. A panel too tall for the screen is drawn smaller.");
            hudScale = builder.defineInRange("hudScale", 1.0, 0.5, 2.0);
            builder.comment("Opacity of the dark backing behind the divine panel, the monument hint and the prayer label.",
                            "At the default 0.8 every line keeps 4.5:1 contrast even over snow; lower values show more of the world.");
            hudBackgroundOpacity = builder.defineInRange("hudBackgroundOpacity", 0.8, 0.0, 1.0);
            builder.comment("How far the prayer bar sits sideways from the centre of the screen (in scaled pixels).");
            prayerOffsetX = builder.defineInRange("prayerOffsetX", 0, -2000, 2000);
            builder.comment("How far the prayer bar sits above the bottom edge of the screen (in scaled pixels).");
            prayerOffsetY = builder.defineInRange("prayerOffsetY", 32, 0, 2000);
            builder.comment("How far the monument hint sits sideways from the crosshair (in scaled pixels).");
            hintOffsetX = builder.defineInRange("hintOffsetX", 0, -2000, 2000);
            builder.comment("How far the monument hint sits below the crosshair; negative values put it above.");
            hintOffsetY = builder.defineInRange("hintOffsetY", 12, -2000, 2000);
            builder.comment("A short hint near the crosshair saying what using and sneak-using a monument will do",
                            "with the item in hand.");
            monumentHints = builder.define("monumentHints", true);
            builder.comment("One-time tutorial toasts for the first rune, the first binding and the first time the codex opens.");
            tutorialToasts = builder.define("tutorialToasts", true);
            builder.comment("Tutorials already shown; clear the list to see them again.");
            shownTutorials = builder.defineListAllowEmpty("shownTutorials", List.of(), o -> o instanceof String);
            builder.comment("Draw the halo above monuments whose owner has completed that god's Ascendant feat.");
            monumentHalo = builder.define("monumentHalo", true);
            builder.comment("Let codex illustrations - several recipes, alternative ingredients, featured items - change on their own.",
                            "When false they change only when stepped with their controls or the arrow keys.");
            codexAutoCycle = builder.define("codexAutoCycle", true);
            builder.comment("How the codex sets its pages: SPREAD shows two pages side by side where they fit, SINGLE always one.");
            codexLayout = builder.defineEnum("codexLayout", CodexLayoutMode.SPREAD);
            builder.comment("Larger codex text: one more screen pixel per font pixel, so it stays crisp at every GUI scale.");
            codexLargeText = builder.define("codexLargeText", false);
            builder.comment("Extra space between lines of codex text, in scaled pixels.");
            codexLineSpacing = builder.defineInRange("codexLineSpacing", 0, 0, 4);
            builder.pop();

            builder.push("vfx");
            builder.comment("Budget for client-side cosmetic particles.",
                            "FULL = full budget, REDUCED = about 45%, MINIMAL = no cosmetic particles.",
                            "Minecraft's particle setting also applies. Danger outlines remain visible at every tier.");
            particleTier = builder.defineEnum("particleTier", ParticleTier.FULL);
            trailsEnabled = builder.comment("Short attack paths, impact sigils, vanilla combat accents and avatar transition flourishes.").define("trailsEnabled", true);
            distortionEnabled = builder.comment("Subtle spatial ribbon undulation; never distorts the screen or danger outlines.")
                    .define("distortionEnabled", false);
            flashesEnabled = builder.comment("Brief brightness accents; disabled by default for comfort.").define("flashesEnabled", false);
            screenShakeEnabled = builder.comment("Gentle camera movement, independent of particle tier.").define("screenShakeEnabled", false);
            vignetteEnabled = builder.comment("Subtle edge tint at phase changes.").define("vignetteEnabled", true);
            ambientEffectsEnabled = builder.comment("Ambience: avatars' idle motes and aura, monument and ruined-idol ambience, the Ascendant halo.")
                    .define("ambientEffectsEnabled", true);
            persistentArenaEffectsEnabled = builder.comment("Persistent area decoration: hazard fields, effect-cloud motes and ritual aura rings.",
                            "Danger outlines always remain, and a ritual aura keeps a dashed outline of its area.")
                    .define("persistentArenaEffectsEnabled", true);
            lodestoneParticlesEnabled = builder.comment("Disable Lodestone cosmetic particles while retaining danger geometry.")
                    .define("lodestoneParticlesEnabled", true);
            maxParticlesPerTick = builder.defineInRange("maxParticlesPerTick", 192, 16, 512);
            maxEncounterParticlesPerTick = builder.defineInRange("maxEncounterParticlesPerTick", 48, 4, 128);
            vfxDistance = builder.comment("Cosmetic VFX culling distance. Essential tells remain visible up to 96 blocks.")
                    .defineInRange("vfxDistance", 64, 16, 96);
            emissiveIntensity = builder.comment("Brightness of avatars' glowing eyes, runes and trim: 0 turns the glow pass off, 1 is full.",
                            "Independent of particles, danger outlines, sounds and camera effects.")
                    .defineInRange("emissiveIntensity", 1.0, 0.0, 1.0);
            playerAnimations = builder.comment("Body animations on players while they pray or perform rites (needs playerAnimator).",
                            "Turning this off clears any such pose at once; the common playerAnimationsEnabled switch also applies.")
                    .define("playerAnimations", true);
            builder.pop();
        }
    }

    public static final class Server {
        // enableHud lives in CLIENT: only the client that draws the overlay reads it.
        public final ForgeConfigSpec.BooleanValue enableApostasyTrials;
        public final ForgeConfigSpec.EnumValue<TrialLogoutPolicy> trialLogoutPolicy;
        public final ForgeConfigSpec.BooleanValue atonementEnabled;
        public final ForgeConfigSpec.IntValue atonementCompletions;
        public final ForgeConfigSpec.BooleanValue returnEnabled;
        public final ForgeConfigSpec.BooleanValue faithReleaseEnabled;
        public final ForgeConfigSpec.IntValue curseRespawnGraceSeconds;

        // --- Guide ---
        public final ForgeConfigSpec.BooleanValue giveCodexOnFirstJoin;

        // --- Rivalry ---
        public final ForgeConfigSpec.EnumValue<RivalryMode> rivalryMode;
        public final ForgeConfigSpec.DoubleValue rivalContestFavor;
        public final ForgeConfigSpec.DoubleValue rivalReconciliationFavor;
        public final ForgeConfigSpec.IntValue rivalReconciliationRadius;
        public final ForgeConfigSpec.BooleanValue legacyRaidOmen;

        // --- Binding ---
        public final ForgeConfigSpec.BooleanValue bindingEnabled;
        public final ForgeConfigSpec.BooleanValue allowReplacementMonuments;
        public final ForgeConfigSpec.BooleanValue allowOwnerRelocation;

        // --- Blessings ---
        public final ForgeConfigSpec.ConfigValue<List<? extends String>> cooldownReducibleItems;

        // --- Devotion ---
        public final ForgeConfigSpec.BooleanValue devotionEnabled;
        public final ForgeConfigSpec.BooleanValue vowsEnabled;
        public final ForgeConfigSpec.DoubleValue timingLeniency;
        public final ForgeConfigSpec.ConfigValue<List<? extends String>> disabledObjectives;

        // --- Challenge Rite and rewards ---
        public final ForgeConfigSpec.BooleanValue challengeEnabled;
        public final ForgeConfigSpec.IntValue challengeMinimumTier;
        public final ForgeConfigSpec.IntValue challengeMaxConcurrent;
        public final ForgeConfigSpec.EnumValue<RewardMode> rewardMode;
        public final ForgeConfigSpec.DoubleValue participationDamageFraction;
        public final ForgeConfigSpec.IntValue participationPresenceSeconds;
        public final ForgeConfigSpec.IntValue reconnectGraceSeconds;

        // --- Offerings ---
        public final ForgeConfigSpec.IntValue bulkOfferMaxUnits;
        public final ForgeConfigSpec.BooleanValue protectValuables;
        public final ForgeConfigSpec.IntValue adventurerHalfLifeMinutes;
        public final ForgeConfigSpec.IntValue classicHalfLifeHours;

        // --- Rituals ---
        public final ForgeConfigSpec.BooleanValue ritualsEnabled;
        public final ForgeConfigSpec.DoubleValue ritualCooldownMultiplier;
        public final ForgeConfigSpec.IntValue ceremonyDurationTicks;

        // --- Living Pantheon (Sacred Sites, Quests, Omens, Orders) ---
        public final ForgeConfigSpec.BooleanValue sacredSitesEnabled;
        public final ForgeConfigSpec.BooleanValue acolyteSpawnsEnabled;
        public final ForgeConfigSpec.BooleanValue divineQuestsEnabled;
        public final ForgeConfigSpec.BooleanValue omensEnabled;
        public final ForgeConfigSpec.IntValue omenMinIntervalMinutes;
        public final ForgeConfigSpec.IntValue worldOmenMinIntervalMinutes;
        public final ForgeConfigSpec.BooleanValue settlementPatronageEnabled;

        // --- Progression ---
        public final ForgeConfigSpec.EnumValue<ProgressionProfile> progressionProfile;
        public final ForgeConfigSpec.DoubleValue favorGainMultiplier;
        public final ForgeConfigSpec.EnumValue<MaintenanceClock> customMaintenanceClock;
        public final ForgeConfigSpec.BooleanValue customOfflineDecay;
        public final ForgeConfigSpec.BooleanValue customPrayerMaintains;
        public final ForgeConfigSpec.IntValue customFaithCooldownMinutes;
        public final ForgeConfigSpec.IntValue customCurseMinutes;
        public final ForgeConfigSpec.BooleanValue customClassicRitualCooldowns;
        public final ForgeConfigSpec.BooleanValue customClassicDepartures;

        private Server(ForgeConfigSpec.Builder builder) {
            builder.push("apostasy");
            builder.comment("Whether leaving a god runs the three-phase departure trial. Off, a departure",
                            "completes at once with its scar and curse. Owner: server. Applies to new departures.");
            enableApostasyTrials = builder.define("enableApostasyTrials", true);
            builder.comment("What a logout does to a running trial. PAUSE removes the trial's summons and",
                            "restarts the phase after a telegraph on return; FAIL ends the trial as failed (a",
                            "hardcore policy, shown in the departure preview). Owner: server.");
            trialLogoutPolicy = builder.defineEnum("trialLogoutPolicy", TrialLogoutPolicy.PAUSE);
            builder.comment("Atonement: completed devotion objectives and kept vows count toward ending a",
                            "latent curse or cleansing the most recent scar's penalties. Owner: server.");
            atonementEnabled = builder.define("atonementEnabled", true);
            builder.comment("How many completions one atonement takes.");
            atonementCompletions = builder.defineInRange("atonementCompletions", 3, 1, 100);
            builder.comment("Return: a former worshipper may restore their ruined idol and rebind to that god",
                            "with no new cooldown; that god's curse ends and its scars stop hurting. Owner: server.");
            returnEnabled = builder.define("returnEnabled", true);
            builder.comment("Let a player whose god was removed from the datapacks release the binding",
                            "themselves, with no scar, curse or cooldown (/runic_gods faith release). Operators",
                            "can always do it for them, even with apostasy disabled. Owner: server.");
            faithReleaseEnabled = builder.define("faithReleaseEnabled", true);
            builder.comment("Seconds after a respawn during which a latent curse applies no effects and no",
                            "extra damage, so a curse can never kill the same player twice in a row. 0 disables.");
            curseRespawnGraceSeconds = builder.defineInRange("curseRespawnGraceSeconds", 60, 0, 600);
            builder.pop();

            builder.push("guide");
            builder.comment("Give each player the Divine Codex the first time they join. Owner: server.");
            giveCodexOnFirstJoin = builder.define("giveCodexOnFirstJoin", true);
            builder.pop();

            builder.push("rivalry");
            builder.comment("How the pantheon's rivalries show up in play. AUTO = CONTESTS.",
                            "OFF: lore only, nothing runs. CONTESTS: voluntary rival contests (a rival god's challenge",
                            "token at your own monument) and reconciliation (rival worshippers praying together); no",
                            "scheduler and no debuffs. LEGACY: the 0.2 follower-count pressure scheduler and its",
                            "debuffs, for packs that want harsher conflict (also needs common rivalPressureEnabled).",
                            "Owner: server. Applies immediately.");
            rivalryMode = builder.defineEnum("mode", RivalryMode.AUTO);
            builder.comment("Favor a contest rite's summoner gains from their patron for defeating the rival avatar.");
            rivalContestFavor = builder.defineInRange("contestFavor", 5.0, 0.0, 50.0);
            builder.comment("Favor each of two rival worshippers gains from reconciling (once per pair per in-game day).");
            rivalReconciliationFavor = builder.defineInRange("reconciliationFavor", 2.0, 0.0, 50.0);
            builder.comment("How close, in blocks, two rival worshippers must pray to reconcile.");
            rivalReconciliationRadius = builder.defineInRange("reconciliationRadius", 8, 2, 64);
            builder.comment("LEGACY only: whether a Rival's Curse may inflict Bad Omen, which starts a raid at the",
                            "next village. Off by default: no rivalry event may trigger a raid unless a pack opts in.");
            legacyRaidOmen = builder.define("legacyRaidOmen", false);
            builder.pop();

            builder.push("binding");
            builder.comment("Whether a bound rune may turn an empty armor stand into a monument.",
                            "Owner: server. Applies immediately.");
            bindingEnabled = builder.define("enabled", true);
            builder.comment("Let a player already bound to a god raise another monument to that same god",
                            "with a matching rune, e.g. after their first one was destroyed. No favor or scar changes.");
            allowReplacementMonuments = builder.define("allowReplacementMonuments", true);
            builder.comment("Let a monument's owner pick it up whole by sneaking while breaking it.",
                            "The dropped item keeps the monument's identity, owner and access list; cooldowns stay with the player.");
            allowOwnerRelocation = builder.define("allowOwnerRelocation", true);
            builder.pop();

            builder.push("progression");
            builder.comment("Balance profile. AUTO = ADVENTURER on a new world, CLASSIC on a world upgraded from 0.2.x.",
                            "ADVENTURER: online-play clocks, no offline favor loss, prayer keeps blessings active,",
                            "  30 minutes of play between faith changes, short nonlethal curses, session-length ritual cooldowns.",
                            "CLASSIC: the 0.2 policy - real-time grace and decay (capped by favorOfflineCatchUpHours),",
                            "  apostasyCooldownDays, each god's curse duration, daily/weekly ritual cooldowns.",
                            "CUSTOM: every value below in [progression.custom] is read individually.",
                            "Run /runic_gods admin config effective to see the values in force. Changing profile converts each",
                            "player's remaining deadlines to the new clock on their next settlement; nothing is reset.");
            progressionProfile = builder.defineEnum("profile", ProgressionProfile.AUTO);
            builder.comment("Multiplies favor gained from prayers, offerings and devotion objectives (not operator commands).");
            favorGainMultiplier = builder.defineInRange("favorGainMultiplier", 1.0, 0.0, 10.0);
            builder.push("custom");
            builder.comment("CUSTOM only. ONLINE measures grace and deadlines in time played; REAL_TIME in wall-clock time.");
            customMaintenanceClock = builder.defineEnum("maintenanceClock", MaintenanceClock.ONLINE);
            builder.comment("CUSTOM only. Whether favor decays for time spent offline (REAL_TIME clock).");
            customOfflineDecay = builder.define("offlineDecay", false);
            builder.comment("CUSTOM only. Whether a completed prayer renews the offering grace window like an offering.");
            customPrayerMaintains = builder.define("prayerMaintains", true);
            builder.comment("CUSTOM only. Faith-change cooldown in minutes of the chosen clock.");
            customFaithCooldownMinutes = builder.defineInRange("faithCooldownMinutes", 30, 0, 525600);
            builder.comment("CUSTOM only. Latent curse length in minutes of the chosen clock (0 = each god's own duration).");
            customCurseMinutes = builder.defineInRange("curseMinutes", 20, 0, 525600);
            builder.comment("CUSTOM only. Use each ritual's classic (daily/weekly) cooldown instead of its adventurer one.");
            customClassicRitualCooldowns = builder.define("classicRitualCooldowns", false);
            builder.comment("CUSTOM only. Classic departures: full curse effects (including lethal ones) and the god's own trial finale.");
            customClassicDepartures = builder.define("classicDepartures", false);
            builder.pop();
            builder.pop();

            builder.push("rituals");
            builder.comment("Master switch for monument rituals (sneak-use with a deity sigil).");
            ritualsEnabled = builder.define("enabled", true);
            builder.comment("Multiplies every ritual cooldown after the profile picked its adventurer or classic value.");
            ritualCooldownMultiplier = builder.defineInRange("cooldownMultiplier", 1.0, 0.0, 10.0);
            builder.comment("Duration in ticks of staged in-world ceremonies at Sacred Altars (60 = 3s, 0 = instant).");
            ceremonyDurationTicks = builder.defineInRange("ceremonyDurationTicks", 60, 0, 200);
            builder.pop();

            builder.push("livingPantheon");
            builder.comment("Enable interactive Sacred Sites, pilgrimages, and Temple Sanctuary summoning.");
            sacredSitesEnabled = builder.define("sacredSitesEnabled", true);
            builder.comment("Allow Temple Sanctuaries to spawn a peaceful caretaker acolyte (at most one per temple).");
            acolyteSpawnsEnabled = builder.define("acolyteSpawnsEnabled", true);
            builder.comment("Enable data-driven Divine Quests and pilgrimage chains.");
            divineQuestsEnabled = builder.define("divineQuestsEnabled", true);
            builder.comment("Enable atmospheric Divine Omens and world manifestations.");
            omensEnabled = builder.define("omensEnabled", true);
            builder.comment("Minimum play minutes between personal divine omens for one player.");
            omenMinIntervalMinutes = builder.defineInRange("omenMinIntervalMinutes", 25, 1, 240);
            builder.comment("Minimum server minutes between server-wide divine manifestations.");
            worldOmenMinIntervalMinutes = builder.defineInRange("worldOmenMinIntervalMinutes", 60, 5, 480);
            builder.comment("Allow villages and settlements near Sacred Sites to register optional religious patronage.");
            settlementPatronageEnabled = builder.define("settlementPatronageEnabled", true);
            builder.pop();

            builder.push("devotion");
            builder.comment("Master switch for devotion objectives and contracts (each god's three tenet objectives).");
            devotionEnabled = builder.define("enabled", true);
            builder.comment("Whether players may swear their patron's optional vow.");
            vowsEnabled = builder.define("vowsEnabled", true);
            builder.comment("Accessibility: multiplies every contract's time limit and widens the Chronyx rhythm window.",
                            "1.0 is the authored timing; 2.0 doubles the time allowed.");
            timingLeniency = builder.defineInRange("timingLeniency", 1.0, 1.0, 3.0);
            builder.comment("Objectives that never progress on this server, by key, e.g. \"runic_gods:viren/harvest_and_replant\".",
                            "Automation (fake players from machines) never earns devotion; disable an objective here",
                            "when a pack's machines or settlements make it meaningless.");
            disabledObjectives = builder.defineListAllowEmpty(List.of("disabledObjectives"), List::of,
                    value -> value instanceof String text && text.matches("[a-z0-9_.-]+:[a-z0-9_./-]+/[a-z0-9_]+"));
            builder.pop();

            builder.push("challenge");
            builder.comment("Whether a challenge token at a matching monument may call that god's avatar.",
                            "This is the standalone route to every avatar: no Battletowers needed.");
            challengeEnabled = builder.define("enabled", true);
            builder.comment("The tier a worshipper must reach first: 1 Initiate, 2 Devout, 3 Exalted, 4 Ascendant.");
            challengeMinimumTier = builder.defineInRange("minimumTier", 2, 1, 4);
            builder.comment("Most Challenge Rite encounters live on the server at once.");
            challengeMaxConcurrent = builder.defineInRange("maxConcurrent", 4, 1, 64);
            builder.pop();

            builder.push("rewards");
            builder.comment("PERSONAL: every eligible victor receives their own first-victory sigil and weapon and rolls",
                            "  their own later weapon with their own pity. SHARED: one weapon roll per victory, by the",
                            "  killer (or the top contributor), and only that roll's miss counts against its roller.");
            rewardMode = builder.defineEnum("mode", RewardMode.PERSONAL);
            builder.comment("Share of the avatar's health a player must deal to be eligible (support players qualify",
                            "with meaningful healing or protection of the fighters instead).");
            participationDamageFraction = builder.defineInRange("damageFraction", 0.01, 0.0, 0.5);
            builder.comment("Seconds a participant must have spent in the arena during the fight.");
            participationPresenceSeconds = builder.defineInRange("presenceSeconds", 10, 0, 600);
            builder.comment("An established participant who disconnected this many seconds before the victory still",
                            "receives their rewards as a claim on their next login.");
            reconnectGraceSeconds = builder.defineInRange("reconnectGraceSeconds", 120, 0, 3600);
            builder.pop();

            builder.push("offerings");
            builder.comment("Most units one sneak-use bulk offering may give, after its preview is confirmed.",
                            "A plain use always offers exactly one unit.");
            bulkOfferMaxUnits = builder.defineInRange("bulkOfferMaxUnits", 64, 1, 64);
            builder.comment("Refuse a plain-use offering of protected items: named or enchanted gear, functional books,",
                            "filled containers, divine weapons and anything in #runic_gods:offering_protected.",
                            "They can still be offered deliberately with a sneak-use preview and confirmation.");
            protectValuables = builder.define("protectValuables", true);
            builder.comment("How quickly a god forgets repeated offerings of one category, as a half-life.",
                            "Online clock (ADVENTURER and CUSTOM/ONLINE): minutes of play.");
            adventurerHalfLifeMinutes = builder.defineInRange("adventurerHalfLifeMinutes", 60, 1, 10080);
            builder.comment("Real-time clock (CLASSIC and CUSTOM/REAL_TIME): wall-clock hours.");
            classicHalfLifeHours = builder.defineInRange("classicHalfLifeHours", 12, 1, 720);
            builder.pop();

            builder.push("blessings");
            builder.comment("Vanilla items whose cooldown a cooldown_reduction blessing shortens, as \"item_id=base_ticks\".",
                            "Only listed items are touched; every other item and mod keeps its own cooldown.",
                            "Runic Gods' own weapon abilities always honour the blessing.");
            cooldownReducibleItems = builder.defineListAllowEmpty(List.of("cooldownReducibleItems"),
                    () -> List.of("minecraft:ender_pearl=20", "minecraft:chorus_fruit=20"),
                    value -> value instanceof String text && text.matches("[a-z0-9_.-]+:[a-z0-9_./-]+=[0-9]{1,5}"));
            builder.pop();
        }
    }
}
