package com.otectus.runic_gods.client.codex;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.codex.CodexDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;

import java.util.Map;

/**
 * Loads the Divine Codex from {@code assets/<namespace>/codex/} in every
 * resource pack, so a pack can add a chapter or replace an entry. A broken
 * file is left out and logged once per reload; the rest of the book stays.
 */
@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CodexLibrary extends SimpleJsonResourceReloadListener {

    private static volatile CodexDefinition.Book book = CodexDefinition.Book.EMPTY;
    private static volatile int generation;

    private CodexLibrary() {
        super(new Gson(), "codex");
    }

    @SubscribeEvent
    public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new CodexLibrary());
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        CodexDefinition.Book built = CodexDefinition.Book.assemble(files);
        for (String problem : built.problems()) {
            RunicGodsMod.LOGGER.warn("Divine Codex: {}", problem);
        }
        book = built;
        generation++;
        RunicGodsMod.LOGGER.debug("Divine Codex: {} chapters, {} entries", built.chapters().size(),
                built.entries().values().stream().mapToInt(java.util.List::size).sum());
    }

    public static CodexDefinition.Book book() {
        return book;
    }

    /** Bumped on every resource reload, so an open codex rebuilds from the new book. */
    public static int generation() {
        return generation;
    }
}
