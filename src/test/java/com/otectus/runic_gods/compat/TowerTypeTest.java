package com.otectus.runic_gods.compat;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The BrassAmber ids the adapter recognises: golems it replaces, obelisks it
 * tells of a defeat, and the golem loot it rolls in a golem's place.
 */
class TowerTypeTest {

    private static ResourceLocation babt(String path) {
        return ResourceLocation.fromNamespaceAndPath(TowerType.BABT_MODID, path);
    }

    @Test
    void everyTowerHasItsGolemAndObelisk() {
        for (TowerType tower : TowerType.values()) {
            assertEquals(Optional.of(tower), TowerType.fromGolemEntityId(babt(tower.babtName() + "_golem")));
            assertEquals(Optional.of(tower), TowerType.fromObeliskEntityId(babt(tower.babtName() + "_obelisk")));
        }
    }

    @Test
    void otherBabtEntitiesAreNeitherGolemNorObelisk() {
        for (String path : new String[]{"land_monolith", "land_destruction", "bt_cultist", "sky_minion",
                "explosion_physics", "fragment_of_obthuuryn", "golem", "obelisk"}) {
            assertTrue(TowerType.fromGolemEntityId(babt(path)).isEmpty(), path);
            assertTrue(TowerType.fromObeliskEntityId(babt(path)).isEmpty(), path);
        }
        assertTrue(TowerType.fromGolemEntityId(babt("land_obelisk")).isEmpty());
        assertTrue(TowerType.fromObeliskEntityId(babt("land_golem")).isEmpty());
    }

    @Test
    void onlyTheBabtNamespaceCounts() {
        assertTrue(TowerType.fromGolemEntityId(ResourceLocation.fromNamespaceAndPath("minecraft", "land_golem")).isEmpty());
        assertTrue(TowerType.fromObeliskEntityId(ResourceLocation.fromNamespaceAndPath("other", "land_obelisk")).isEmpty());
        assertTrue(TowerType.fromGolemEntityId(null).isEmpty());
        assertTrue(TowerType.fromObeliskEntityId(null).isEmpty());
    }

    @Test
    void guardianLootIsTheGolemsOwnTable() {
        // BABT 3.0.0-beta3.2.1 ships data/ba_bt/loot_tables/entities/<tower>_golem.json, one <tower>_golem_eye each.
        assertEquals(babt("entities/land_golem"), TowerType.LAND.golemLootTable());
        assertEquals(babt("entities/ocean_golem"), TowerType.OCEAN.golemLootTable());
        assertEquals(babt("core_golem_eye"), TowerType.CORE.guardianEyeItem());
    }
}
