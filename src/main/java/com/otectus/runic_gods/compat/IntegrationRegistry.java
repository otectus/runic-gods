package com.otectus.runic_gods.compat;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.RunicGodsConfig;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * What each integration really does in this install. Detection alone never
 * makes an integration ACTIVE: a required library is ACTIVE because the mod
 * depends on it, an adapter is ACTIVE only after its own probe or its host's
 * plugin hook has run, and a mod that is merely present is AVAILABLE - noticed,
 * with no Runic Gods feature behind it - so nothing is promised that is not
 * implemented. The table is printed by {@code /runic_gods admin integrations}
 * and logged once at startup.
 */
public final class IntegrationRegistry {

    /** The observable state of one integration. */
    public enum State {
        /** The mod is not installed. */
        NOT_INSTALLED,
        /** Installed; Runic Gods has no adapter for it, or its adapter has not run yet. */
        AVAILABLE,
        /** The adapter is initialized and its capabilities work. */
        ACTIVE,
        /** The adapter runs with some capabilities missing. */
        PARTIAL,
        /** Installed in a version the adapter was not built for; the adapter stays off. */
        UNSUPPORTED_VERSION,
        /** The adapter threw while initializing; it is off and the reason is logged once. */
        FAILED,
        /** Installed but switched off in the configuration. */
        DISABLED;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Every integration Runic Gods knows about, and what it does when active. */
    public enum Integration {
        GECKOLIB("geckolib", "4.", true, "boss rigs and animations"),
        LODESTONE("lodestone", null, true, "client visual effects"),
        CURIOS("curios", null, true, "required by Lodestone on Forge 1.20.1; Runic Gods adds no Curios slots"),
        BATTLETOWERS(TowerType.BABT_MODID, null, false, "tower golems become god avatars"),
        IRONS_SPELLS("irons_spellbooks", null, false, "avatars cast their declared spells; scroll drops; player summons count as allies"),
        SIMPLY_SWORDS("simplyswords", null, false, "avatar weapons drawn from Simply Swords"),
        JADE("jade", "11.", false, "monument and ruined idol tooltips (client)"),
        JEI("jei", "15.", false, "rune binding recipes, item notes and per-god subtypes (client)"),
        PLAYER_ANIMATOR("playeranimator", null, false, "player body animations for prayer and rituals (client)"),
        FTB_TEAMS("ftbteams", null, false, "FTB Teams parties share monument access, friendly-fire protection and rituals"),
        IMMERSIVE_BREWING("immersive_brewing", null, false, "kettle brews and alembic batches credit Nyxara brewing devotion"),
        IMMERSIVE_ENCHANTING("immersive_enchanting", null, false, "enchanting rituals credit Nyxara arcane breadth devotion"),
        IMMERSIVE_TANNING("immersive_tanning", null, false, "leatherwork stitching credits Aurex craft evidence and equipment devotion"),
        IMMERSIVE_JEWELRY("immersive_jewelry", null, false, "jewelry crafting credits Aurex craft evidence and equipment devotion"),
        IMMERSIVE_SMITHING("immersive_smithing", null, false, "no adapter; quenched items credit crafting via ItemCraftedEvent"),
        PETTING("petting", null, false, "tamed pets are protected allies; avatars and summons reject taming treats"),
        RECRUITS("recruits", null, false, "peaceful and owned recruits count as allies and credit their commander"),
        ARS_NOUVEAU("ars_nouveau", null, false, "Ars Nouveau familiars are protected allies and credit their caster"),
        CORPSE("corpse", null, false, "retained items leave drops before corpse creation; Rite of Passing can summon loaded corpses"),
        RUNECRAFT_CORE("runecraftcore", null, false, "no adapter; external bridge handles coin tithes, devotion trades and blessing coin discounts"),
        NUMISMATIC_OVERHAUL("numismaticoverhaul", null, false, "no adapter; coins excluded from duplication and pouches protected from offering"),
        RIGHT_CLICK_HARVEST("rightclickharvest", null, false, "no adapter; fires BreakEvent and EntityPlaceEvent for harvest/replant tracking"),
        KINDRED("kindred", null, false, "no adapter; god avatars excluded from bonding via entity type boss tags"),
        MCA_REBORN("mca", null, false, "hostile MCA villagers excluded from citizen protection; MCA zombie villagers count as worthy foes"),
        MCA_CONVERSATIONS("mcaconversations", null, false, "contextual religious dialogue & divine milestone social events"),
        MCA_QUESTS("mcaquests", null, false, "settlement quests grant patron order standing"),
        MCA_REPUTATION("mcareputation", null, false, "settlement patronage recognizes MCA reputation standing"),
        MCA_KINGDOMS("mcakingdoms", null, false, "binds settlement patronage to authoritative MCAKingdoms settlements"),
        MCA_CRIME("mcacrime", null, false, "divine avatar and trial encounters exempt from crime flags"),
        MCA_ACTIVITIES("mcaactivities", null, false, "respects MCA villager leases and rewards settlement service"),
        TOWNSTEAD("townstead", null, false, "reads Townstead villages for settlement patronage and emits sacred chronicles"),
        RUNIC_SKILLS("runicskills", null, false, "domain-aligned Runic Skills level-ups grant religious order standing"),
        RUNIC_RACES("runic_races", null, false, "culturally aware priest greetings without mandatory patron choices"),
        RUNIC_CLASSES("runicclasses", null, false, "class-aware priest greetings and optional thematic deity affinities"),
        RPG_LORE("rpg_lore", null, false, "sacred sites, steles, and sanctuary scrolls unlock RPGLore deity texts"),
        MAGIC_NPCS("magicnpcs", null, false, "recognizes MagicNPCs divine school casters cleanly"),
        ARS_N_SPELLS("ars_n_spells", null, false, "ceremonies and Nyxara rites restore unified Ars 'n Spells mana"),
        IMMERSIVE_WOOL("immersive_wool", null, false, "woven textiles and spun wool credit Aurex craft devotion"),
        GUIDE_TOME("guidetome", null, false, "Divine Codex registered in #guidetome:guide_books and protected via #runic_gods:never_offer"),
        KUBEJS("kubejs", null, false, "no adapter; scripts may listen to the Runic Gods Forge events"),
        FTB_QUESTS("ftbquests", null, false, "no adapter; quests may use the Runic Gods advancements"),
        PATCHOULI("patchouli", null, false, "no adapter; the Divine Codex needs no guide mod"),
        BETTER_COMBAT("bettercombat", null, false, "no adapter"),
        EPIC_FIGHT("epicfight", null, false, "no adapter"),
        APOTHEOSIS("apotheosis", null, false, "no adapter; blessing attributes are ordinary modifiers"),
        ORIGINS("origins", null, false, "no adapter"),
        GRAVESTONE("gravestone", null, false, "no adapter; Mortyss's grave objective switches to its fallback; retained items leave the drops first"),
        TOMBSTONE("tombstone", null, false, "no adapter; Mortyss's grave objective switches to its fallback"),
        LOOTR("lootr", null, false, "no adapter; unique rewards are personal claims, not chest loot");

        public final String modId;
        @Nullable
        final String testedPrefix;
        final boolean required;
        public final String purpose;

        Integration(String modId, @Nullable String testedPrefix, boolean required, String purpose) {
            this.modId = modId;
            this.testedPrefix = testedPrefix;
            this.required = required;
            this.purpose = purpose;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** A state with its reason, as shown to an operator. */
    public record Report(Integration integration, State state, String version, String detail) {
    }

    private static final Map<Integration, Report> REPORTS = new EnumMap<>(Integration.class);
    /** Set by a host mod's plugin hook (JEI, Jade, playerAnimator) when it actually runs ours. */
    private static final Map<Integration, String> HOOKED = new EnumMap<>(Integration.class);

    private IntegrationRegistry() {
    }

    /** Evaluates every integration once; called from common setup. */
    public static synchronized void init() {
        REPORTS.clear();
        int active = 0;
        for (Integration integration : Integration.values()) {
            Report report = evaluate(integration);
            REPORTS.put(integration, report);
            if (report.state() == State.ACTIVE || report.state() == State.PARTIAL) active++;
            if (report.state() == State.FAILED || report.state() == State.UNSUPPORTED_VERSION) {
                RunicGodsMod.LOGGER.warn("[RunicGods] Integration {} is {}: {}", integration.key(), report.state(), report.detail());
            }
        }
        RunicGodsMod.LOGGER.info("[RunicGods] Integrations: {} working, {} installed but not active (no adapter, or a client-side hook), {} absent",
                active, REPORTS.values().stream().filter(r -> r.state() == State.AVAILABLE).count(),
                REPORTS.values().stream().filter(r -> r.state() == State.NOT_INSTALLED).count());
    }

    /** A host mod ran our plugin: the adapter is live (client-side integrations report here). */
    public static synchronized void markHooked(Integration integration, String detail) {
        HOOKED.put(integration, detail);
        REPORTS.put(integration, evaluate(integration));
    }

    public static synchronized Report report(Integration integration) {
        return REPORTS.computeIfAbsent(integration, IntegrationRegistry::evaluate);
    }

    public static State state(Integration integration) {
        return report(integration).state();
    }

    public static boolean active(Integration integration) {
        State state = state(integration);
        return state == State.ACTIVE || state == State.PARTIAL;
    }

    /**
     * Whether a host-hooked plugin may register at all: a host outside the
     * version the plugin was built against keeps the adapter off, as reported.
     */
    public static boolean mayHook(Integration integration) {
        return state(integration) != State.UNSUPPORTED_VERSION;
    }

    private static Report evaluate(Integration integration) {
        var container = ModList.get() == null ? java.util.Optional.<net.minecraftforge.fml.ModContainer>empty()
                : ModList.get().getModContainerById(integration.modId);
        if (container.isEmpty()) {
            return new Report(integration, State.NOT_INSTALLED, "-", integration.required ? "required but missing" : "-");
        }
        String version = container.get().getModInfo().getVersion().toString();
        if (integration.testedPrefix != null && !version.startsWith(integration.testedPrefix)) {
            return new Report(integration, State.UNSUPPORTED_VERSION, version,
                    "built against " + integration.testedPrefix + "x; the adapter stays off");
        }
        if (integration.required) {
            return new Report(integration, State.ACTIVE, version, integration.purpose);
        }
        try {
            return switch (integration) {
                case BATTLETOWERS -> switch (BrassAmberBattletowersCompat.status()) {
                    case ACTIVE -> new Report(integration, State.ACTIVE, version, integration.purpose);
                    case DISABLED -> new Report(integration, State.DISABLED, version, "babtIntegrationEnabled = false");
                    case ABSENT -> new Report(integration, State.NOT_INSTALLED, version, "-");
                };
                case IRONS_SPELLS -> probed(integration, version, () -> switch (IronsSpellsCompat.capability()) {
                    case "cast" -> State.ACTIVE;
                    case "lookup" -> State.PARTIAL;
                    default -> State.UNSUPPORTED_VERSION;
                });
                case SIMPLY_SWORDS -> new Report(integration, State.ACTIVE, version, integration.purpose);
                case FTB_TEAMS -> new Report(integration, FtbTeamsCompat.status(), version, FtbTeamsCompat.detail());
                case IMMERSIVE_BREWING -> new Report(integration, ImmersiveCompat.brewingStatus(), version, ImmersiveCompat.brewingDetail());
                case IMMERSIVE_ENCHANTING -> new Report(integration, ImmersiveCompat.enchantingStatus(), version, ImmersiveCompat.enchantingDetail());
                case IMMERSIVE_TANNING -> new Report(integration, ImmersiveCompat.tanningStatus(), version, ImmersiveCompat.tanningDetail());
                case IMMERSIVE_JEWELRY -> new Report(integration, ImmersiveCompat.jewelryStatus(), version, ImmersiveCompat.jewelryDetail());
                case IMMERSIVE_WOOL -> new Report(integration, ImmersiveCompat.woolStatus(), version, ImmersiveCompat.woolDetail());
                case PETTING -> new Report(integration, ModEntityRelations.pettingStatus(), version, ModEntityRelations.pettingDetail());
                case RECRUITS -> new Report(integration, ModEntityRelations.recruitsStatus(), version, ModEntityRelations.recruitsDetail());
                case ARS_NOUVEAU -> new Report(integration, ModEntityRelations.arsStatus(), version, ModEntityRelations.arsDetail());
                case MCA_REBORN -> new Report(integration, ModEntityRelations.mcaStatus(), version, ModEntityRelations.mcaDetail());
                case MCA_CONVERSATIONS -> new Report(integration, com.otectus.runic_gods.compat.mca.McaEcosystemCompat.conversationsStatus(), version, com.otectus.runic_gods.compat.mca.McaEcosystemCompat.conversationsDetail());
                case MCA_QUESTS -> new Report(integration, com.otectus.runic_gods.compat.mca.McaEcosystemCompat.questsStatus(), version, com.otectus.runic_gods.compat.mca.McaEcosystemCompat.questsDetail());
                case MCA_REPUTATION -> new Report(integration, com.otectus.runic_gods.compat.mca.McaEcosystemCompat.reputationStatus(), version, com.otectus.runic_gods.compat.mca.McaEcosystemCompat.reputationDetail());
                case MCA_KINGDOMS -> new Report(integration, com.otectus.runic_gods.compat.mca.McaEcosystemCompat.kingdomsStatus(), version, com.otectus.runic_gods.compat.mca.McaEcosystemCompat.kingdomsDetail());
                case MCA_CRIME -> new Report(integration, com.otectus.runic_gods.compat.mca.McaEcosystemCompat.crimeStatus(), version, com.otectus.runic_gods.compat.mca.McaEcosystemCompat.crimeDetail());
                case MCA_ACTIVITIES -> new Report(integration, com.otectus.runic_gods.compat.mca.McaEcosystemCompat.activitiesStatus(), version, com.otectus.runic_gods.compat.mca.McaEcosystemCompat.activitiesDetail());
                case TOWNSTEAD -> new Report(integration, com.otectus.runic_gods.compat.mca.TownsteadCompat.status(), version, com.otectus.runic_gods.compat.mca.TownsteadCompat.detail());
                case RUNIC_SKILLS -> new Report(integration, com.otectus.runic_gods.compat.ecosystem.RunicSuiteCompat.skillsStatus(), version, com.otectus.runic_gods.compat.ecosystem.RunicSuiteCompat.skillsDetail());
                case RUNIC_CLASSES -> new Report(integration, com.otectus.runic_gods.compat.ecosystem.RunicSuiteCompat.classesStatus(), version, com.otectus.runic_gods.compat.ecosystem.RunicSuiteCompat.classesDetail());
                case RUNIC_RACES -> new Report(integration, com.otectus.runic_gods.compat.ecosystem.RunicSuiteCompat.racesStatus(), version, com.otectus.runic_gods.compat.ecosystem.RunicSuiteCompat.racesDetail());
                case RPG_LORE -> new Report(integration, com.otectus.runic_gods.compat.ecosystem.RpgLoreCompat.status(), version, com.otectus.runic_gods.compat.ecosystem.RpgLoreCompat.detail());
                case MAGIC_NPCS -> new Report(integration, com.otectus.runic_gods.compat.ecosystem.MagicEcosystemCompat.magicNpcsStatus(), version, com.otectus.runic_gods.compat.ecosystem.MagicEcosystemCompat.magicNpcsDetail());
                case ARS_N_SPELLS -> new Report(integration, com.otectus.runic_gods.compat.ecosystem.MagicEcosystemCompat.arsNSpellsStatus(), version, com.otectus.runic_gods.compat.ecosystem.MagicEcosystemCompat.arsNSpellsDetail());
                case CORPSE -> new Report(integration, CorpseCompat.status(), version, CorpseCompat.detail());
                case JADE, JEI, PLAYER_ANIMATOR -> HOOKED.containsKey(integration)
                        ? new Report(integration, State.ACTIVE, version, HOOKED.get(integration))
                        : new Report(integration, State.AVAILABLE, version, "waiting for its plugin hook (client side)");
                default -> new Report(integration, State.AVAILABLE, version, integration.purpose);
            };
        } catch (Throwable e) {
            return new Report(integration, State.FAILED, version, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    private static Report probed(Integration integration, String version, Supplier<State> probe) {
        State state = probe.get();
        return new Report(integration, state, version, state == State.ACTIVE ? integration.purpose
                : state == State.PARTIAL ? "spell lookup only; casting API not recognized"
                : "API not recognized; avatars use their fallback actions");
    }

    /** One line per integration, for the operator command. */
    public static java.util.List<Component> describe() {
        java.util.List<Component> lines = new java.util.ArrayList<>();
        for (Integration integration : Integration.values()) {
            Report report = report(integration);
            if (report.state() == State.NOT_INSTALLED && !debug()) continue;
            lines.add(Component.translatable("runic_gods.integration.line", integration.key(),
                    Component.translatable("runic_gods.integration.state." + report.state().key()), report.version(),
                    report.detail()));
        }
        return lines;
    }

    private static boolean debug() {
        try {
            return RunicGodsConfig.COMMON.debugModCompat.get();
        } catch (RuntimeException e) {
            return false;
        }
    }
}
