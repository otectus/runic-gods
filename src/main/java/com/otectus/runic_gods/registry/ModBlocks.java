package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.RuinedIdolBlock;
import com.otectus.runic_gods.content.SoulCandleBlock;
import com.otectus.runic_gods.content.TemporaryBossBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, RunicGodsMod.MODID);

    // Blast-proof and unpushable: a monument is moved only by its owner's
    // deliberate relocation, never by a creeper or a piston.
    public static final RegistryObject<Block> MONUMENT = BLOCKS.register("monument",
            () -> new MonumentBlock(BlockBehaviour.Properties.copy(Blocks.STONE)
                    .strength(3.0f, 1200.0f)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)));

    public static final RegistryObject<Block> RUINED_IDOL = BLOCKS.register("ruined_idol",
            () -> new RuinedIdolBlock(BlockBehaviour.Properties.copy(Blocks.STONE)
                    .strength(2.0f, 4.0f)
                    .noOcclusion()));

    // --- Sacred Site architecture & ceremonial blocks ---

    public static final RegistryObject<Block> SACRED_ALTAR = BLOCKS.register("sacred_altar",
            () -> new com.otectus.runic_gods.content.SacredAltarBlock(BlockBehaviour.Properties.copy(Blocks.STONE_BRICKS)
                    .strength(4.0f, 1200.0f)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(com.otectus.runic_gods.content.SacredAltarBlock.CONSECRATED) ? 6 : 0)
                    .pushReaction(PushReaction.BLOCK)));

    public static final RegistryObject<Block> SACRED_BRAZIER = BLOCKS.register("sacred_brazier",
            () -> new com.otectus.runic_gods.content.SacredBrazierBlock(BlockBehaviour.Properties.copy(Blocks.STONE_BRICKS)
                    .strength(2.5f, 6.0f)
                    .noOcclusion()
                    .lightLevel(state -> state.getValue(com.otectus.runic_gods.content.SacredBrazierBlock.LIT) ? 13 : 0)));

    public static final RegistryObject<Block> INSCRIBED_STELE = BLOCKS.register("inscribed_stele",
            () -> new com.otectus.runic_gods.content.InscribedSteleBlock(BlockBehaviour.Properties.copy(Blocks.STONE_BRICKS)
                    .strength(2.5f, 6.0f)
                    .noOcclusion()));

    public static final RegistryObject<Block> SANCTUARY_PILLAR = BLOCKS.register("sanctuary_pillar",
            () -> new com.otectus.runic_gods.content.SanctuaryPillarBlock(BlockBehaviour.Properties.copy(Blocks.STONE_BRICKS)
                    .strength(2.5f, 6.0f)));

    // --- Temporary arena blocks ---
    // Raised by a boss for the length of one fight: free to break, drop nothing,
    // and swept up by the encounter controller when the fight ends.

    public static final RegistryObject<Block> CONSTRUCT_ANCHOR = BLOCKS.register("construct_anchor",
            () -> new TemporaryBossBlock(temporary().sound(SoundType.STONE), 400));

    public static final RegistryObject<Block> SOUL_CANDLE = BLOCKS.register("soul_candle",
            () -> new SoulCandleBlock(temporary().noCollission().sound(SoundType.CANDLE), 2400));

    public static final RegistryObject<Block> LIFEWOOD_ROOTS = BLOCKS.register("lifewood_roots",
            () -> new TemporaryBossBlock(temporary().noCollission().sound(SoundType.VINE), 200));

    public static final RegistryObject<Block> HEALING_BLOOM = BLOCKS.register("healing_bloom",
            () -> new TemporaryBossBlock(temporary().noCollission().sound(SoundType.GRASS), 400));

    /** Shared shape of every temporary arena block: breakable, dropless, unpushable. */
    private static BlockBehaviour.Properties temporary() {
        return BlockBehaviour.Properties.of()
                .instabreak()
                .noLootTable()
                .noOcclusion()
                .pushReaction(PushReaction.DESTROY);
    }

    private ModBlocks() {
    }
}
