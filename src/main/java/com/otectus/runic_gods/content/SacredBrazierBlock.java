package com.otectus.runic_gods.content;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Sacred Brazier: ceremonial flame basin (NeoForge 1.21.1).
 */
public class SacredBrazierBlock extends Block {

    public static final BooleanProperty LIT = BooleanProperty.create("lit");
    public static final EnumProperty<MonumentDeity> DEITY = EnumProperty.create("deity", MonumentDeity.class);

    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(3, 0, 3, 13, 4, 13),
            Block.box(5, 4, 5, 11, 10, 11),
            Block.box(2, 10, 2, 14, 15, 14));

    public SacredBrazierBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(LIT, false)
                .setValue(DEITY, MonumentDeity.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT, DEITY);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    public boolean ignite(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getValue(LIT)) {
            return false;
        }
        level.setBlock(pos, state.setValue(LIT, true), 3);
        level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.55f, 1.25f);
        return true;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!state.getValue(LIT) && (held.is(Items.FLINT_AND_STEEL) || held.is(Items.FIRE_CHARGE)
                || held.getItem() instanceof com.otectus.runic_gods.item.CeremonialIncenseItem)) {
            if (!level.isClientSide()) {
                ignite((ServerLevel) level, pos, state);
                if (held.is(Items.FLINT_AND_STEEL) && !player.getAbilities().instabuild) {
                    held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                } else if (held.is(Items.FIRE_CHARGE) && !player.getAbilities().instabuild) {
                    held.shrink(1);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (state.getValue(LIT) && player.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                level.setBlock(pos, state.setValue(LIT, false), 3);
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5f, 1.2f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        return InteractionResult.PASS;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) return;
        double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.35;
        double y = pos.getY() + 0.95;
        double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.35;
        MonumentDeity deity = state.getValue(DEITY);
        boolean soulFlame = deity == MonumentDeity.MORTYSS || deity == MonumentDeity.NYXARA || deity == MonumentDeity.CHRONYX;
        level.addParticle(soulFlame ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.FLAME, x, y, z, 0.0, 0.015, 0.0);
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.SMOKE, x, y + 0.1, z, 0.0, 0.025, 0.0);
        }
    }
}
