package com.otectus.runic_gods.content;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Carved masonry column used in divine shrines and temple sanctuaries. */
public class SanctuaryPillarBlock extends Block {

    public static final EnumProperty<MonumentDeity> DEITY = EnumProperty.create("deity", MonumentDeity.class);

    public SanctuaryPillarBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(DEITY, MonumentDeity.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DEITY);
    }
}
