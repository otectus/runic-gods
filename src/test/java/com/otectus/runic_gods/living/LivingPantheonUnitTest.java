package com.otectus.runic_gods.living;

import com.google.gson.JsonParser;
import com.otectus.runic_gods.TestBootstrap;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.item.DivineAttunement;
import com.otectus.runic_gods.network.CeremonySyncPacket;
import com.otectus.runic_gods.omen.OmenDefinition;
import com.otectus.runic_gods.order.OrderStandingState;
import com.otectus.runic_gods.order.ReligiousOrderDefinition;
import com.otectus.runic_gods.quest.DivineQuestDefinition;
import com.otectus.runic_gods.site.SacredSiteDefinition;
import com.otectus.runic_gods.site.SacredSiteRegistry;
import com.otectus.runic_gods.status.HudState;
import com.otectus.runic_gods.worldstate.GodWorldState;
import com.otectus.runic_gods.worldstate.RewardLedger;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for Runic Gods 0.4.0 Living Pantheon data schemas, persistence
 * migrations, Order standing, Attunement scaling, Sacred Site registry, and
 * Protocol 8 packets on NeoForge 1.21.1.
 */
class LivingPantheonUnitTest {

    private static final Path DATA = Path.of("src/main/resources/data/runic_gods/runic_gods");

    @BeforeAll
    static void bootstrap() {
        TestBootstrap.ensure();
    }

    @Test
    void schema3PlayerDataMigratesLosslesslyToSchema4AndRoundTripsLivingPantheonState() {
        CompoundTag legacy = new CompoundTag();
        legacy.putInt("SchemaVersion", 3);
        legacy.putString("ChosenGodId", "runic_gods:aurex");
        legacy.putFloat("Favor", 420.0f);
        legacy.putString("BlessingState", "ACTIVE");
        legacy.putString("CurrentTier", "EXALTED");

        PlayerDivinityData data = new PlayerDivinityData();
        data.load(legacy);
        assertEquals("runic_gods:aurex", data.getChosenGodId());
        assertEquals(420.0f, data.getFavor(), 0.001f);

        // Mutate every new schema-4 Living Pantheon subsystem
        data.getQuests().start("runic_gods:pilgrimage_aurex", 1000L);
        data.getQuests().setStage(1, 2);
        data.getQuests().markCompleted("runic_gods:atonement_pilgrimage", 5000L);
        data.getOrders().addStanding("runic_gods:order_aurex", 80);
        data.getOrders().setActiveOrderId("runic_gods:order_aurex");
        UUID siteId = UUID.randomUUID();
        data.getPilgrimages().markDiscovered(siteId.toString());
        data.getPilgrimages().markPilgrimage(siteId.toString(), 2000L);
        data.getPilgrimages().markSteleRead("runic_gods:aurex/temple");
        data.getAttunements().setTier("runic_gods:aurex", 2);
        data.getOmens().activate("runic_gods:omen_aurex", "runic_gods:aurex", 2000L, 2400L, 36000L);

        CompoundTag saved = data.save();
        assertEquals(PlayerDivinityData.CURRENT_SCHEMA, saved.getInt("SchemaVersion"));

        PlayerDivinityData reloaded = new PlayerDivinityData();
        reloaded.load(saved);

        assertEquals("runic_gods:pilgrimage_aurex", reloaded.getQuests().activeQuestId());
        assertEquals(1, reloaded.getQuests().stageIndex());
        assertEquals(2, reloaded.getQuests().stageProgress());
        assertTrue(reloaded.getQuests().isCompleted("runic_gods:atonement_pilgrimage"));
        assertEquals(80, reloaded.getOrders().standing("runic_gods:order_aurex"));
        assertEquals(OrderStandingState.Rank.WARDEN, reloaded.getOrders().rank("runic_gods:order_aurex"));
        assertEquals("runic_gods:order_aurex", reloaded.getOrders().activeOrderId());
        assertTrue(reloaded.getPilgrimages().hasDiscovered(siteId.toString()));
        assertEquals(2000L, reloaded.getPilgrimages().lastPilgrimageTick(siteId.toString()));
        assertTrue(reloaded.getPilgrimages().readSteles().contains("runic_gods:aurex/temple"));
        assertEquals(2, reloaded.getAttunements().tier("runic_gods:aurex"));
        assertEquals("runic_gods:omen_aurex", reloaded.getOmens().activeOmenId());
        assertEquals(saved, reloaded.save(), "schema-4 save/load must be a fixed point");
    }

    @Test
    void schema5WorldStateMigratesToSchema6WithSitesSettlementsOmensAndSeasonalCooldowns() {
        CompoundTag schema5 = new CompoundTag();
        schema5.putInt("SchemaVersion", 5);

        GodWorldState world = GodWorldState.load(schema5);
        assertEquals(GodWorldState.SCHEMA_VERSION, world.schemaVersion());

        BlockPos center = new BlockPos(128, 70, -64);
        var site = world.sacredSites().registerOrGet(null, "runic_gods:viren",
                SacredSiteRegistry.SiteKind.TEMPLE, "minecraft:overworld", center, 18, "runic_gods:temple_viren", 100L);
        var same = world.sacredSites().registerOrGet(null, "runic_gods:viren",
                SacredSiteRegistry.SiteKind.TEMPLE, "minecraft:overworld", center.offset(4, 0, -3), 18, "", 200L);
        assertEquals(site.siteId(), same.siteId());

        var nether = world.sacredSites().registerOrGet(null, "runic_gods:viren",
                SacredSiteRegistry.SiteKind.TEMPLE, "minecraft:the_nether", center, 18, "", 300L);
        assertNotEquals(site.siteId(), nether.siteId());

        world.settlements().put(new com.otectus.runic_gods.order.SettlementFaithRegistry.Entry(
                "village_1", "Greenhaven", "minecraft:overworld", center,
                "runic_gods:viren", "runic_gods:order_viren", 25, 2, 400L));
        world.worldOmen().start("runic_gods:omen_viren", "runic_gods:viren", "minecraft:overworld", center, 400L, 3600L);
        world.recordSeasonalPlot("minecraft:overworld|10,64,10", 5000L, 12000L);
        world.rewards().grant("quest:1", UUID.randomUUID(), "runic_gods:viren", RewardLedger.Kind.QUEST_REWARD, ItemStack.EMPTY, 500L);

        CompoundTag saved = world.save(new CompoundTag());
        assertEquals(GodWorldState.SCHEMA_VERSION, saved.getInt("SchemaVersion"));

        GodWorldState reloaded = GodWorldState.load(saved);
        assertEquals(2, reloaded.sacredSites().all().size());
        assertEquals(site.siteId(), reloaded.sacredSites().findAt("minecraft:overworld", center).orElseThrow().siteId());
        assertTrue(reloaded.settlements().findNear("minecraft:overworld", center, 32).isPresent());
        assertEquals("runic_gods:viren", reloaded.settlements().findNear("minecraft:overworld", center, 32).get().patronGodId());
        assertEquals("runic_gods:omen_viren", reloaded.worldOmen().activeOmenId());
        assertEquals(5000L, reloaded.seasonalPlotLastTick("minecraft:overworld|10,64,10"));
        assertEquals(saved, reloaded.save(new CompoundTag()), "schema-6 world state round-trip must be a fixed point");
    }

    @Test
    void allShippedLivingPantheonDatapackDefinitionsParseCleanly() throws Exception {
        int sites = 0;
        try (var stream = Files.list(DATA.resolve("sacred_sites"))) {
            for (Path p : stream.filter(f -> f.toString().endsWith(".json")).toList()) {
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath("runic_gods", p.getFileName().toString().replace(".json", ""));
                var parsed = SacredSiteDefinition.fromJson(id, JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)));
                assertTrue(parsed.isPresent(), "failed to parse sacred site " + p);
                sites++;
            }
        }
        assertEquals(16, sites, "expected 16 built-in sacred sites (8 shrines + 8 temples)");

        int quests = 0;
        try (var stream = Files.list(DATA.resolve("quests"))) {
            for (Path p : stream.filter(f -> f.toString().endsWith(".json")).toList()) {
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath("runic_gods", p.getFileName().toString().replace(".json", ""));
                var parsed = DivineQuestDefinition.fromJson(id, JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)));
                assertTrue(parsed.isPresent(), "failed to parse quest " + p);
                quests++;
            }
        }
        assertTrue(quests >= 9, "expected at least 9 built-in divine quests");

        int omens = 0;
        try (var stream = Files.list(DATA.resolve("omens"))) {
            for (Path p : stream.filter(f -> f.toString().endsWith(".json")).toList()) {
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath("runic_gods", p.getFileName().toString().replace(".json", ""));
                var parsed = OmenDefinition.fromJson(id, JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)));
                assertTrue(parsed.isPresent(), "failed to parse omen " + p);
                omens++;
            }
        }
        assertTrue(omens >= 10, "expected at least 10 built-in divine omens");

        int orders = 0;
        try (var stream = Files.list(DATA.resolve("orders"))) {
            for (Path p : stream.filter(f -> f.toString().endsWith(".json")).toList()) {
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath("runic_gods", p.getFileName().toString().replace(".json", ""));
                var parsed = ReligiousOrderDefinition.fromJson(id, JsonParser.parseString(Files.readString(p, StandardCharsets.UTF_8)));
                assertTrue(parsed.isPresent(), "failed to parse order " + p);
                orders++;
            }
        }
        assertEquals(8, orders, "expected 8 built-in religious orders");
    }

    @Test
    void malformedLivingPantheonJsonFailsClosedWithoutThrowing() {
        ResourceLocation bad = ResourceLocation.fromNamespaceAndPath("test", "broken");
        assertTrue(SacredSiteDefinition.fromJson(bad, JsonParser.parseString("{}")).isEmpty());
        assertTrue(SacredSiteDefinition.fromJson(bad, JsonParser.parseString("{\"god_id\":\"not valid!!\"}")).isEmpty());
        assertTrue(DivineQuestDefinition.fromJson(bad, JsonParser.parseString("{\"stages\":[]}")).isEmpty());
        assertTrue(DivineQuestDefinition.fromJson(bad, JsonParser.parseString("{\"stages\":[{\"type\":\"bogus\"}]}")).isEmpty());
        assertTrue(OmenDefinition.fromJson(bad, JsonParser.parseString("{\"god_id\":\"bad space\"}")).isEmpty());
        assertTrue(OmenDefinition.fromJson(bad, JsonParser.parseString("{\"effect_id\":\"bad space\"}")).isEmpty());
        assertTrue(ReligiousOrderDefinition.fromJson(bad, JsonParser.parseString("{}")).isEmpty());
    }

    @Test
    void orderStandingRanksAndAttunementMultipliersFollowProgressionCurve() {
        OrderStandingState state = new OrderStandingState();
        String order = "runic_gods:order_meridian";
        assertEquals(OrderStandingState.Rank.OUTSIDER, state.rank(order));
        state.addStanding(order, 10);
        assertEquals(OrderStandingState.Rank.SUPPLICANT, state.rank(order));
        state.addStanding(order, 25);
        assertEquals(OrderStandingState.Rank.ACOLYTE, state.rank(order));
        state.addStanding(order, 40);
        assertEquals(OrderStandingState.Rank.WARDEN, state.rank(order));
        state.addStanding(order, 65);
        assertEquals(OrderStandingState.Rank.REPRESENTATIVE, state.rank(order));
        state.addStanding(order, -500);
        assertTrue(state.standing(order) >= -100, "standing should respect floor");

        assertEquals(0.0f, DivineAttunement.bonusDamage(0));
        assertEquals(1.0f, DivineAttunement.bonusDamage(1));
        assertEquals(2.0f, DivineAttunement.bonusDamage(2));
        assertEquals(3.0f, DivineAttunement.bonusDamage(3));
        assertEquals(0.90, DivineAttunement.cooldownMultiplier(1), 0.0001);
        assertEquals(0.82, DivineAttunement.cooldownMultiplier(2), 0.0001);
        assertEquals(0.75, DivineAttunement.cooldownMultiplier(3), 0.0001);
        assertEquals("devoted", DivineAttunement.tierKey(1));
        assertEquals("exalted", DivineAttunement.tierKey(2));
        assertEquals("ascendant", DivineAttunement.tierKey(3));
    }

    @Test
    void ceremonySyncAndProtocol8HudStateRoundTripCleanly() {
        RegistryAccess registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        RegistryFriendlyByteBuf buf = RegistryFriendlyByteBuf.decorator(registries).apply(Unpooled.buffer());
        CeremonySyncPacket in = new CeremonySyncPacket(
                new BlockPos(12, 65, -34), "runic_gods:nyxara", new ItemStack(Items.AMETHYST_SHARD), 20, 60, true);
        CeremonySyncPacket.STREAM_CODEC.encode(buf, in);
        CeremonySyncPacket out = CeremonySyncPacket.STREAM_CODEC.decode(buf);
        assertEquals(0, buf.readableBytes());
        assertEquals(in.altarPos(), out.altarPos());
        assertEquals(in.godId(), out.godId());
        assertEquals(Items.AMETHYST_SHARD, out.displayStack().getItem());
        assertEquals(20, out.elapsedTicks());
        assertEquals(60, out.totalTicks());
        assertTrue(out.active());
        buf.release();

        // Also confirm empty display stack encodes/decodes safely via OPTIONAL_STREAM_CODEC
        RegistryFriendlyByteBuf emptyBuf = RegistryFriendlyByteBuf.decorator(registries).apply(Unpooled.buffer());
        CeremonySyncPacket emptyIn = new CeremonySyncPacket(
                new BlockPos(1, 64, 1), "runic_gods:aurex", ItemStack.EMPTY, 0, 60, false);
        CeremonySyncPacket.STREAM_CODEC.encode(emptyBuf, emptyIn);
        CeremonySyncPacket emptyOut = CeremonySyncPacket.STREAM_CODEC.decode(emptyBuf);
        assertEquals(0, emptyBuf.readableBytes());
        assertTrue(emptyOut.displayStack().isEmpty());
        emptyBuf.release();

        FriendlyByteBuf hudBuf = new FriendlyByteBuf(Unpooled.buffer());
        HudState hudIn = new HudState(0L, 0, 0, 0L, 0, "", 0, 0, 3, 0L, 0L,
                100, "spark", "pilgrimage_mortyss|1/3|0/1", "runic_gods:omen_mortyss");
        hudIn.encode(hudBuf);
        HudState hudOut = HudState.decode(hudBuf);
        assertEquals(0, hudBuf.readableBytes());
        assertEquals(100, hudOut.sanguinePactTicks());
        assertEquals("spark", hudOut.entropyNext());
        assertEquals("pilgrimage_mortyss|1/3|0/1", hudOut.questSummary());
        assertEquals("runic_gods:omen_mortyss", hudOut.activeOmen());
        hudBuf.release();
    }
}
