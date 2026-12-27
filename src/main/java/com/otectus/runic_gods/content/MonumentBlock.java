package com.otectus.runic_gods.content;

import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.monument.MonumentActionResolver;
import com.otectus.runic_gods.monument.MonumentGestures;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.prayer.PrayerManager;
import com.otectus.runic_gods.prayer.PrayerSession;
import com.otectus.runic_gods.registry.ModBlockEntities;
import com.otectus.runic_gods.registry.ModBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * The altar. Every use is classified by {@link MonumentActionResolver} and run
 * by {@link MonumentGestures}; this class only translates vanilla's hooks.
 */
public class MonumentBlock extends Block implements EntityBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<MonumentDeity> DEITY = EnumProperty.create("deity", MonumentDeity.class);

    /** Plinth, pillar and capstone: a little narrower than a full block above the base. */
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(0, 0, 0, 16, 4, 16),
            Block.box(3, 4, 3, 13, 13, 13),
            Block.box(1, 13, 1, 15, 16, 15));

    public MonumentBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(DEITY, MonumentDeity.NONE));
    }

    /** The state a freshly raised monument for {@code godId} takes, facing its raiser. */
    public static BlockState stateFor(@Nullable ResourceLocation godId, Direction facing) {
        Direction horizontal = facing.getAxis().isHorizontal() ? facing : Direction.NORTH;
        return ModBlocks.MONUMENT.get().defaultBlockState()
                .setValue(FACING, horizontal)
                .setValue(DEITY, MonumentDeity.of(godId));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, DEITY);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // A relocated monument carries its god in the item's block-entity tag.
        String godId = null;
        var beTag = net.minecraft.world.item.BlockItem.getBlockEntityData(context.getItemInHand());
        if (beTag != null && beTag.contains("GodId")) {
            godId = beTag.getString("GodId");
        }
        return defaultBlockState()
                .setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(DEITY, MonumentDeity.of(godId));
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return ModBlockEntities.MONUMENT.get().create(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof MonumentBlockEntity monument)) {
            return InteractionResult.PASS;
        }

        MonumentActionResolver.Action action = MonumentGestures.classify(player, monument, hand);
        if (action == MonumentActionResolver.Action.PASS || action == MonumentActionResolver.Action.DEFER) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        MonumentGestures.perform(serverPlayer, monument, hand, action);
        return InteractionResult.CONSUME;
    }

    /**
     * A relocated monument is the same altar: its item carried the exact block
     * entity data (see the loot table's copy_nbt), so only the owner's home
     * record needs to learn the new position. Cooldowns live on the player and
     * are untouched either way.
     */
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable net.minecraft.world.entity.LivingEntity placer,
                            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof MonumentBlockEntity monument) {
            MonumentGestures.onRelocated((net.minecraft.server.level.ServerLevel) level, pos, monument);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter level,
                                List<Component> tooltip, TooltipFlag flag) {
        var beTag = net.minecraft.world.item.BlockItem.getBlockEntityData(stack);
        if (beTag != null && beTag.contains("GodId")) {
            tooltip.add(Component.translatable("runic_gods.monument.tooltip.relocated",
                    beTag.contains("OwnerName") ? beTag.getString("OwnerName") : "?")
                    .withStyle(ChatFormatting.GOLD));
        }
        tooltip.add(Component.translatable("runic_gods.monument.tooltip")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("runic_gods.monument.tooltip2")
                .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!RunicGodsConfig.COMMON.monumentAmbientParticles.get()) return;
        if (!(level.getBlockEntity(pos) instanceof MonumentBlockEntity monument)) return;

        String godId = monument.getGodId();
        if (godId == null || godId.isEmpty()) return;
        if (monument.hasHalo()) {
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () ->
                    com.otectus.runic_gods.client.ClientPacketHooks.monumentHalo(godId, pos, random));
        }
        if (random.nextInt(12) != 0) return;
        net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT, () -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.monumentAmbient(godId, pos));
    }

    /**
     * A destroyed monument takes its prayers and its previews with it. The break
     * event only covers a player mining it; this also catches explosions, pistons
     * and command replacement.
     */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && !level.isClientSide() && level.getServer() != null) {
            for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
                Optional<PrayerSession> session = PrayerManager.getSession(player.getUUID());
                if (session.isPresent() && session.get().getMonumentPos().equals(pos)
                        && session.get().getDimension().equals(level.dimension())) {
                    PrayerManager.cancelPrayer(player);
                }
            }
            PendingConfirmation.clearForMonument(level, pos);
            com.otectus.runic_gods.ceremony.CeremonyManager.cancelForAltar(level, pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
