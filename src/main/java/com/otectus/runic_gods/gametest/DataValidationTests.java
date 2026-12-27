package com.otectus.runic_gods.gametest;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.data.validation.Diagnostic;
import com.otectus.runic_gods.data.validation.GodDefinitionValidator;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Proves the shipped god definitions survive load-time validation against the
 * live registries: nothing is rejected, so a validation regression shows up here
 * rather than as a boss quietly holding the wrong weapon.
 */
@GameTestHolder(RunicGodsMod.MODID)
@PrefixGameTestTemplate(false)
public class DataValidationTests {

    private static final String BATCH = "data_validation";
    private static final int EXPECTED_GODS = 8;

    @GameTest(templateNamespace = RunicGodsMod.MODID, template = "gametest_arena",
            timeoutTicks = 400, batch = BATCH)
    public static void builtInsProduceNoValidationErrors(GameTestHelper helper) {
        Map<ResourceLocation, GodDefinition> gods = RunicGodsDataManager.getGods();
        helper.assertTrue(gods.size() == EXPECTED_GODS,
                "expected " + EXPECTED_GODS + " loaded gods, found " + gods.size() + ": " + gods.keySet());

        GodDefinitionValidator validator = GodDefinitionValidator.production();
        List<Diagnostic> errors = new ArrayList<>();
        for (Map.Entry<ResourceLocation, GodDefinition> entry : gods.entrySet()) {
            for (Diagnostic diagnostic : validator.validate(entry.getKey(), entry.getValue())) {
                if (diagnostic.isError()) errors.add(diagnostic);
            }
        }
        helper.assertTrue(errors.isEmpty(), "re-validation reported errors: " + format(errors));

        // The server's own load must have been just as clean, or a god was dropped
        List<Diagnostic> loadErrors = RunicGodsDataManager.getLastDiagnostics().stream()
                .filter(Diagnostic::isError)
                .toList();
        helper.assertTrue(loadErrors.isEmpty(), "load-time validation reported errors: " + format(loadErrors));

        helper.succeed();
    }

    private static String format(List<Diagnostic> diagnostics) {
        return diagnostics.stream().map(Diagnostic::format).toList().toString();
    }
}
