package com.otectus.runic_gods.compat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.otectus.runic_gods.TestBootstrap;
import com.otectus.runic_gods.devotion.DevotionEvents;
import com.otectus.runic_gods.devotion.VowType;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SE-014 regressions:
 * - Reflective MCA {@code VillagerEntityMCA#isHostile()} resolution with zero static MCA linkage.
 * - Hostile MCA villagers (outlaws/bandits/cultists) are excluded from {@link ModEntityRelations#isFriendlyCitizen}
 *   and do not trigger {@code VowType.HARM_NO_CITIZEN} in {@link DevotionEvents#onHurt(LivingHurtEvent)}, while
 *   peaceful MCA villagers, vanilla villagers, and peaceful golems remain protected.
 * - {@code #runic_gods:worthy_mobs} includes optional MCA zombie villager entries.
 */
class ModEntityRelationsTest {

    static {
        TestBootstrap.ensure();
    }

    private static final Unsafe UNSAFE = loadUnsafe();

    private static Unsafe loadUnsafe() {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (Unsafe) field.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T allocate(Class<T> type) {
        try {
            return (T) UNSAFE.allocateInstance(type);
        } catch (InstantiationException e) {
            throw new RuntimeException(e);
        }
    }

    public static class StubLevel extends Level {
        protected StubLevel() {
            super(null, null, null, null, null, false, false, 0L, 0);
        }

        @Override
        public boolean isClientSide() {
            return false;
        }

        @Override
        @Nullable
        public MinecraftServer getServer() {
            return null;
        }

        @Override public void sendBlockUpdated(net.minecraft.core.BlockPos p, net.minecraft.world.level.block.state.BlockState o, net.minecraft.world.level.block.state.BlockState n, int f) {}
        @Override public void playSeededSound(@Nullable net.minecraft.world.entity.player.Player p, double x, double y, double z, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> s, net.minecraft.sounds.SoundSource c, float v, float pi, long se) {}
        @Override public void playSeededSound(@Nullable net.minecraft.world.entity.player.Player p, net.minecraft.world.entity.Entity e, net.minecraft.core.Holder<net.minecraft.sounds.SoundEvent> s, net.minecraft.sounds.SoundSource c, float v, float pi, long se) {}
        @Override public String gatherChunkSourceStats() { return ""; }
        @Override @Nullable public net.minecraft.world.entity.Entity getEntity(int id) { return null; }
        @Override @Nullable public net.minecraft.world.level.saveddata.maps.MapItemSavedData getMapData(net.minecraft.world.level.saveddata.maps.MapId mapId) { return null; }
        @Override public void setMapData(net.minecraft.world.level.saveddata.maps.MapId mapId, net.minecraft.world.level.saveddata.maps.MapItemSavedData data) {}
        @Override public net.minecraft.world.level.saveddata.maps.MapId getFreeMapId() { return new net.minecraft.world.level.saveddata.maps.MapId(0); }
        @Override public net.minecraft.world.TickRateManager tickRateManager() { return null; }
        @Override public net.minecraft.world.item.alchemy.PotionBrewing potionBrewing() { return null; }
        @Override public void destroyBlockProgress(int id, net.minecraft.core.BlockPos pos, int progress) {}
        @Override public net.minecraft.world.scores.Scoreboard getScoreboard() { return null; }
        @Override public net.minecraft.world.item.crafting.RecipeManager getRecipeManager() { return null; }
        @Override protected net.minecraft.world.level.entity.LevelEntityGetter<net.minecraft.world.entity.Entity> getEntities() { return null; }
        @Override public net.minecraft.world.ticks.LevelTickAccess<net.minecraft.world.level.block.Block> getBlockTicks() { return null; }
        @Override public net.minecraft.world.ticks.LevelTickAccess<net.minecraft.world.level.material.Fluid> getFluidTicks() { return null; }
        @Override public net.minecraft.world.level.chunk.ChunkSource getChunkSource() { return null; }
        @Override public void levelEvent(@Nullable net.minecraft.world.entity.player.Player p, int type, net.minecraft.core.BlockPos pos, int data) {}
        @Override public void gameEvent(net.minecraft.core.Holder<net.minecraft.world.level.gameevent.GameEvent> e, net.minecraft.world.phys.Vec3 pos, net.minecraft.world.level.gameevent.GameEvent.Context ctx) {}
        @Override public void setDayTimeFraction(float dayTimeFraction) {}
        @Override public float getDayTimeFraction() { return 0f; }
        @Override public float getDayTimePerTick() { return 0f; }
        @Override public void setDayTimePerTick(float dayTimePerTick) {}
        @Override public net.minecraft.core.RegistryAccess registryAccess() { return null; }
        @Override public net.minecraft.world.flag.FeatureFlagSet enabledFeatures() { return null; }
        @Override public float getShade(Direction direction, boolean shade) { return 1f; }
        @Override public List<? extends net.minecraft.world.entity.player.Player> players() { return List.of(); }
        @Override public net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> getUncachedNoiseBiome(int x, int y, int z) { return null; }
    }

    public static class StubServerPlayer extends ServerPlayer {
        public StubServerPlayer() {
            super(null, null, null, null);
        }
    }

    public static class FakeMcaVillager extends Villager {
        boolean hostile;
        boolean throwOnHostile;
        @Nullable LivingEntity currentTarget;
        Level stubLevel;

        public FakeMcaVillager() {
            super(null, null);
        }

        public boolean isHostile() {
            if (throwOnHostile) {
                throw new IllegalStateException("simulated MCA error");
            }
            return hostile;
        }

        @Override
        @Nullable
        public LivingEntity getTarget() {
            return currentTarget;
        }

        @Override
        public Level level() {
            return stubLevel;
        }
    }

    public static class FakeVanillaVillager extends Villager {
        @Nullable LivingEntity currentTarget;
        Level stubLevel;

        public FakeVanillaVillager() {
            super(null, null);
        }

        @Override
        @Nullable
        public LivingEntity getTarget() {
            return currentTarget;
        }

        @Override
        public Level level() {
            return stubLevel;
        }
    }

    public static class FakeIronGolem extends IronGolem {
        @Nullable LivingEntity currentTarget;
        Level stubLevel;

        public FakeIronGolem() {
            super(null, null);
        }

        @Override
        @Nullable
        public LivingEntity getTarget() {
            return currentTarget;
        }

        @Override
        public Level level() {
            return stubLevel;
        }
    }

    public static class FakeShulker extends Shulker {
        Level stubLevel;

        public FakeShulker() {
            super(null, null);
        }

        @Override
        @Nullable
        public LivingEntity getTarget() {
            return null;
        }

        @Override
        public Level level() {
            return stubLevel;
        }
    }

    public static class FakeCow extends Cow {
        Level stubLevel;

        public FakeCow() {
            super(null, null);
        }

        @Override
        public Level level() {
            return stubLevel;
        }
    }

    public static class InvalidReturnTypeMcaStub {
        public String isHostile() {
            return "true";
        }
    }

    private static StubServerPlayer stubPlayer() {
        return allocate(StubServerPlayer.class);
    }

    @Test
    void resolveMcaHostileProbeSkipsMissingAndInvalidCandidates() {
        ModEntityRelations.McaHostileProbe probe = ModEntityRelations.resolveMcaHostileProbe(
                "com.example.nonexistent.VillagerEntityMCA",
                InvalidReturnTypeMcaStub.class.getName(),
                FakeMcaVillager.class.getName());
        assertNotNull(probe, "should resolve valid VillagerEntityMCA candidate after skipping missing/invalid ones");
        assertEquals(FakeMcaVillager.class, probe.villagerClass());

        FakeMcaVillager hostile = allocate(FakeMcaVillager.class);
        hostile.hostile = true;
        assertTrue(probe.isHostile(hostile));

        FakeMcaVillager peaceful = allocate(FakeMcaVillager.class);
        peaceful.hostile = false;
        assertFalse(probe.isHostile(peaceful));

        FakeMcaVillager throwing = allocate(FakeMcaVillager.class);
        throwing.throwOnHostile = true;
        assertFalse(probe.isHostile(throwing), "reflective error in isHostile() must fail safe as false");

        assertNull(ModEntityRelations.resolveMcaHostileProbe("com.example.nonexistent.VillagerEntityMCA"));
    }

    @Test
    void hostileMcaVillagerIsNotFriendlyCitizenWhilePeacefulCitizensRemainProtected() throws Exception {
        ModEntityRelations.McaHostileProbe probe = ModEntityRelations.resolveMcaHostileProbe(FakeMcaVillager.class.getName());
        assertNotNull(probe);

        StubServerPlayer player = stubPlayer();

        FakeMcaVillager outlaw = allocate(FakeMcaVillager.class);
        outlaw.hostile = true;
        outlaw.currentTarget = null; // Has not acquired the player as target yet.

        FakeMcaVillager peacefulMca = allocate(FakeMcaVillager.class);
        peacefulMca.hostile = false;

        FakeMcaVillager attackingGuard = allocate(FakeMcaVillager.class);
        attackingGuard.hostile = false;
        attackingGuard.currentTarget = player;

        FakeVanillaVillager vanillaVillager = allocate(FakeVanillaVillager.class);
        FakeIronGolem peacefulGolem = allocate(FakeIronGolem.class);
        FakeIronGolem angryGolem = allocate(FakeIronGolem.class);
        angryGolem.currentTarget = player;
        FakeShulker shulker = allocate(FakeShulker.class);

        try (AutoCloseable ignored = ModEntityRelations.withMcaHostileProbeForTests(probe)) {
            assertTrue(ModEntityRelations.isHostileMcaVillager(outlaw));
            assertFalse(ModEntityRelations.isHostileMcaVillager(peacefulMca));
            assertFalse(ModEntityRelations.isHostileMcaVillager(vanillaVillager));

            assertFalse(ModEntityRelations.isFriendlyCitizen(outlaw, player),
                    "hostile MCA outlaw must not count as a friendly citizen even before acquiring player target");
            assertFalse(ModEntityRelations.isFriendlyCitizen(outlaw, null),
                    "hostile MCA outlaw must not count as a friendly citizen for null-actor ally checks");

            assertTrue(ModEntityRelations.isFriendlyCitizen(peacefulMca, player));
            assertTrue(ModEntityRelations.isFriendlyCitizen(peacefulMca, null));
            assertFalse(ModEntityRelations.isFriendlyCitizen(attackingGuard, player),
                    "villager actively targeting the player must not block self-defense");

            assertTrue(ModEntityRelations.isFriendlyCitizen(vanillaVillager, player));
            assertTrue(ModEntityRelations.isFriendlyCitizen(peacefulGolem, player));
            assertFalse(ModEntityRelations.isFriendlyCitizen(angryGolem, player));
            assertFalse(ModEntityRelations.isFriendlyCitizen(shulker, player),
                    "Enemy AbstractGolem (Shulker) must never count as a friendly citizen");
        }
    }

    @Test
    void devotionHurtHandlerExemptsHostileMcaVillagersAndShulkersButProtectsPeacefulCitizens() throws Exception {
        ModEntityRelations.McaHostileProbe probe = ModEntityRelations.resolveMcaHostileProbe(FakeMcaVillager.class.getName());
        assertNotNull(probe);

        StubLevel level = allocate(StubLevel.class);
        StubServerPlayer player = stubPlayer();
        DamageSource source = new DamageSource(null, player);

        FakeMcaVillager outlaw = allocate(FakeMcaVillager.class);
        outlaw.stubLevel = level;
        outlaw.hostile = true;

        FakeMcaVillager peacefulMca = allocate(FakeMcaVillager.class);
        peacefulMca.stubLevel = level;
        peacefulMca.hostile = false;

        FakeIronGolem peacefulGolem = allocate(FakeIronGolem.class);
        peacefulGolem.stubLevel = level;

        FakeIronGolem angryGolem = allocate(FakeIronGolem.class);
        angryGolem.stubLevel = level;
        angryGolem.currentTarget = player;

        FakeShulker shulker = allocate(FakeShulker.class);
        shulker.stubLevel = level;

        FakeCow cow = allocate(FakeCow.class);
        cow.stubLevel = level;

        try (AutoCloseable ignored = ModEntityRelations.withMcaHostileProbeForTests(probe)) {
            assertNull(DevotionEvents.harmVowViolation(outlaw, player),
                    "hostile MCA outlaw must not trigger HARM_NO_CITIZEN");
            assertNull(DevotionEvents.harmVowViolation(angryGolem, player),
                    "iron golem targeting the player must not trigger HARM_NO_CITIZEN");
            assertNull(DevotionEvents.harmVowViolation(shulker, player),
                    "Shulker (Enemy AbstractGolem) must not trigger HARM_NO_CITIZEN");

            assertEquals(VowType.HARM_NO_CITIZEN, DevotionEvents.harmVowViolation(peacefulMca, player),
                    "peaceful MCA villager must still trigger HARM_NO_CITIZEN");
            assertEquals(VowType.HARM_NO_CITIZEN, DevotionEvents.harmVowViolation(peacefulGolem, player),
                    "peaceful iron golem must still trigger HARM_NO_CITIZEN");
            assertEquals(VowType.HARM_NO_WILDLIFE, DevotionEvents.harmVowViolation(cow, player),
                    "peaceful animal must still trigger HARM_NO_WILDLIFE");

            // End-to-end event handler check: exempt targets return cleanly without invoking DevotionService.violate.
            DevotionEvents.onHurt(new LivingDamageEvent.Pre(outlaw, new DamageContainer(source, 4.0f)));
            DevotionEvents.onHurt(new LivingDamageEvent.Pre(angryGolem, new DamageContainer(source, 4.0f)));
            DevotionEvents.onHurt(new LivingDamageEvent.Pre(shulker, new DamageContainer(source, 4.0f)));
            assertFalse(player.hasAttachments(),
                    "onHurt must not touch player divinity attachment for exempt hostile targets");
        }
    }

    @Test
    void noStaticMcaLinkageInCompatOrDevotion() throws IOException {
        List<Path> files = List.of(
                Path.of("src/main/java/com/otectus/runic_gods/compat/ModEntityRelations.java"),
                Path.of("src/main/java/com/otectus/runic_gods/devotion/DevotionEvents.java"));
        List<String> bannedImports = List.of(
                "import forge.net.conczin.mca.",
                "import net.conczin.mca.",
                "import forge.net.mca.",
                "import net.mca.");
        for (Path file : files) {
            String src = Files.readString(file, StandardCharsets.UTF_8);
            for (String banned : bannedImports) {
                assertFalse(src.contains(banned), file + " must not statically import MCA (" + banned + ")");
            }
        }
    }

    @Test
    void worthyMobsTagIncludesOptionalMcaZombieVillagers() throws IOException {
        Path tagFile = Path.of("src/main/resources/data/runic_gods/tags/entity_type/worthy_mobs.json");
        JsonObject root = JsonParser.parseString(Files.readString(tagFile, StandardCharsets.UTF_8)).getAsJsonObject();
        JsonArray values = root.getAsJsonArray("values");
        assertNotNull(values, "worthy_mobs.json must declare a values array");

        Map<String, Boolean> optionalEntries = new HashMap<>();
        boolean hasVanillaZombieVillager = false;
        for (JsonElement element : values) {
            if (element.isJsonPrimitive() && "minecraft:zombie_villager".equals(element.getAsString())) {
                hasVanillaZombieVillager = true;
            } else if (element.isJsonObject()) {
                JsonObject obj = element.getAsJsonObject();
                if (obj.has("id") && obj.has("required")) {
                    optionalEntries.put(obj.get("id").getAsString(), obj.get("required").getAsBoolean());
                }
            }
        }

        assertTrue(hasVanillaZombieVillager, "minecraft:zombie_villager must remain in worthy_mobs.json");
        assertEquals(Boolean.FALSE, optionalEntries.get("mca:male_zombie_villager"),
                "mca:male_zombie_villager must be present with required=false");
        assertEquals(Boolean.FALSE, optionalEntries.get("mca:female_zombie_villager"),
                "mca:female_zombie_villager must be present with required=false");
    }
}
