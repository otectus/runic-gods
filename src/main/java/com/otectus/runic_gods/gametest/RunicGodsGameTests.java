package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Registers the mod's GameTest holder classes with Forge.
 *
 * Tests only run when the {@code forge.enabledGameTestNamespaces} property
 * includes {@code runic_gods}, which the client/server/gameTestServer run
 * configs all set.
 */
@Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class RunicGodsGameTests {

    @SubscribeEvent
    public static void onRegisterGameTests(RegisterGameTestsEvent event) {
        event.register(HarnessTests.class);
        event.register(BossPersistenceTests.class);
        event.register(BabtReplacementTests.class);
        event.register(BossArchetypeTests.class);
        event.register(FallbackProfileTests.class);
        event.register(DataValidationTests.class);
        event.register(BossLootTests.class);
        event.register(SigilTests.class);
        event.register(EncounterTests.class);
        event.register(EncounterRulesTests.class);
        event.register(EncounterRulesTests2.class);
    }
}
