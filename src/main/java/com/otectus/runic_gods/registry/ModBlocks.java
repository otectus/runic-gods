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
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(RunicGodsMod.MODID);

    public static final DeferredBlock<Block> MONUMENT = BLOCKS.register("monument",
            () -> new MonumentBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                    .strength(3.0f, 1200.0f)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)));

    public static final DeferredBlock<Block> RUINED_IDOL = BLOCKS.register("ruined_idol",
            () -> new RuinedIdolBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)
                    .strength(2.0f, 4.0f)
                    .noOcclusion()));

    public static final DeferredBlock<Block> SACRED_ALTAR = BLOCKS.register("sacred_altar",
            () -> new com.otectus.runic_gods.content.SacredAltarBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_BRICKS)
                    .strength(4.0f, 1200.0f)
                    .lightLevel(state -> state.getValue(com.otectus.runic_gods.content.SacredAltarBlock.CONSECRATED) ? 9 : 2)
                    .noOcclusion()
                    .pushReaction(PushReaction.BLOCK)));

    public static final DeferredBlock<Block> SACRED_BRAZIER = BLOCKS.register("sacred_brazier",
            () -> new com.otectus.runic_gods.content.SacredBrazierBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_BRICKS)
                    .strength(2.5f, 6.0f)
                    .lightLevel(state -> state.getValue(com.otectus.runic_gods.content.SacredBrazierBlock.LIT) ? 13 : 0)
                    .noOcclusion()));

    public static final DeferredBlock<Block> INSCRIBED_STELE = BLOCKS.register("inscribed_stele",
            () -> new com.otectus.runic_gods.content.InscribedSteleBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_BRICKS)
                    .strength(3.0f, 12.0f)
                    .noOcclusion()));

    public static final DeferredBlock<Block> SANCTUARY_PILLAR = BLOCKS.register("sanctuary_pillar",
            () -> new com.otectus.runic_gods.content.SanctuaryPillarBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE_BRICKS)
                    .strength(3.0f, 12.0f)));

    public static final DeferredBlock<Block> CONSTRUCT_ANCHOR = BLOCKS.register("construct_anchor",
            () -> new TemporaryBossBlock(temporary().sound(SoundType.STONE), 400));

    public static final DeferredBlock<Block> SOUL_CANDLE = BLOCKS.register("soul_candle",
            () -> new SoulCandleBlock(temporary().noCollission().sound(SoundType.CANDLE), 2400));

    public static final DeferredBlock<Block> LIFEWOOD_ROOTS = BLOCKS.register("lifewood_roots",
            () -> new TemporaryBossBlock(temporary().noCollission().sound(SoundType.VINE), 200));

    public static final DeferredBlock<Block> HEALING_BLOOM = BLOCKS.register("healing_bloom",
            () -> new TemporaryBossBlock(temporary().noCollission().sound(SoundType.GRASS), 400));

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
