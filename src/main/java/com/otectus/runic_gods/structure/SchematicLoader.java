package com.otectus.runic_gods.structure;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.config.ShrineConfig;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Loads custom .nbt schematics from config/runic_gods/schematics/ and maps them
 * to god IDs. Schematics use the naming convention: {god_id}.nbt
 * (e.g., aurex.nbt maps to runic_gods:aurex).
 *
 * Initialized on server start, cleared on server stop.
 */
public final class SchematicLoader {

    private static final Map<String, StructureTemplate> CACHE = new HashMap<>();

    private SchematicLoader() {
    }

    /**
     * Scans the schematics folder and loads all .nbt files into StructureTemplate objects.
     * Called during ServerStartingEvent.
     */
    public static void init(MinecraftServer server) {
        CACHE.clear();

        if (!ShrineConfig.INSTANCE.useCustomSchematics.get()) {
            RunicGodsMod.LOGGER.debug("[RunicGods] Custom schematics disabled — skipping schematic load");
            return;
        }

        String folderName = ShrineConfig.INSTANCE.schematicFolder.get();
        Path schematicsDir = FMLPaths.CONFIGDIR.get().resolve(RunicGodsMod.MODID).resolve(folderName);

        if (!Files.isDirectory(schematicsDir)) {
            RunicGodsMod.LOGGER.info("[RunicGods] Schematics directory not found: {}", schematicsDir);
            return;
        }

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(schematicsDir, "*.nbt")) {
            for (Path nbtFile : stream) {
                String fileName = nbtFile.getFileName().toString();
                // Strip .nbt extension to get the god ID
                String rawId = fileName.substring(0, fileName.length() - 4);
                // Convert to full resource location format:
                //   aurex.nbt → runic_gods:aurex
                //   mygods_zeus.nbt → mygods:zeus (underscore before first _ becomes namespace)
                String godId = toGodId(rawId);

                try (InputStream is = Files.newInputStream(nbtFile)) {
                    CompoundTag tag = NbtIo.readCompressed(is);
                    StructureTemplate template = new StructureTemplate();
                    template.load(server.registryAccess().lookupOrThrow(Registries.BLOCK), tag);
                    CACHE.put(godId, template);
                    RunicGodsMod.LOGGER.info("[RunicGods] Loaded schematic '{}' for god '{}'", fileName, godId);
                } catch (IOException e) {
                    RunicGodsMod.LOGGER.error("[RunicGods] Failed to load schematic '{}': {}", fileName, e.getMessage());
                }
            }
        } catch (IOException e) {
            RunicGodsMod.LOGGER.error("[RunicGods] Failed to scan schematics directory: {}", e.getMessage());
        }

        RunicGodsMod.LOGGER.info("[RunicGods] Loaded {} custom schematic(s)", CACHE.size());
    }

    /**
     * Clears the schematic cache. Called during ServerStoppingEvent.
     */
    public static void clear() {
        CACHE.clear();
    }

    /**
     * Returns the custom schematic for a god, if one was loaded.
     *
     * @param godId the full god ID (e.g., "runic_gods:aurex")
     * @return the loaded StructureTemplate, or empty if no custom schematic exists
     */
    public static Optional<StructureTemplate> getSchematic(String godId) {
        return Optional.ofNullable(CACHE.get(godId));
    }

    /**
     * Converts a schematic filename (without extension) to a god ID.
     * If the name contains an underscore, the part before the first underscore
     * is the namespace: "mygods_zeus" → "mygods:zeus".
     * Otherwise, defaults to "runic_gods:" namespace: "aurex" → "runic_gods:aurex".
     */
    private static String toGodId(String rawName) {
        int underscoreIdx = rawName.indexOf('_');
        if (underscoreIdx > 0 && underscoreIdx < rawName.length() - 1) {
            // Check if this is a known runic_gods god name — if so, don't split
            if (isKnownGod(rawName)) {
                return "runic_gods:" + rawName;
            }
            String namespace = rawName.substring(0, underscoreIdx);
            String path = rawName.substring(underscoreIdx + 1);
            return namespace + ":" + path;
        }
        return "runic_gods:" + rawName;
    }

    private static boolean isKnownGod(String name) {
        return switch (name) {
            case "aurex", "nyxara", "khelr", "viren", "mortyss",
                 "chronyx", "meridian", "umbriel" -> true;
            default -> false;
        };
    }
}
