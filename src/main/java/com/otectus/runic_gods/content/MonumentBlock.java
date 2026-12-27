package com.otectus.runic_gods.content;

import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.monument.MonumentActionResolver;
import com.otectus.runic_gods.monument.MonumentGestures;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.prayer.PrayerManager;
import com.otectus.runic_gods.prayer.PrayerSession;
import com.otectus.runic_gods.registry.ModBlockEntities;
import com.otectus.runic_gods.registry.ModBlocks;
import com.otectus.runic_gods.util.ClientDist;
import com.otectus.runic_gods.util.ItemDataUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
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

public class MonumentBlock extends Block implements EntityBlock {

    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<MonumentDeity> DEITY = EnumProperty.create("deity", MonumentDeity.class);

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
        String godId = null;
        CompoundTag beTag = ItemDataUtil.getBlockEntityTagCopy(context.getItemInHand());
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
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof MonumentBlockEntity monument)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        MonumentActionResolver.Action action = MonumentGestures.classify(player, monument, hand);
        if (action == MonumentActionResolver.Action.PASS || action == MonumentActionResolver.Action.DEFER) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        MonumentGestures.perform(serverPlayer, monument, hand, action);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof MonumentBlockEntity monument)) {
            return InteractionResult.PASS;
        }
        MonumentActionResolver.Action action = MonumentGestures.classify(player, monument, InteractionHand.MAIN_HAND);
        if (action == MonumentActionResolver.Action.PASS || action == MonumentActionResolver.Action.DEFER) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        MonumentGestures.perform(serverPlayer, monument, InteractionHand.MAIN_HAND, action);
        return InteractionResult.CONSUME;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable net.minecraft.world.entity.LivingEntity placer,
                            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof MonumentBlockEntity monument) {
            // Loot table copy_custom_data stores relocated data under CUSTOM_DATA.BlockEntityTag
            CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
            if (custom != null && !custom.isEmpty()) {
                CompoundTag tag = custom.copyTag();
                if (tag.contains("BlockEntityTag")) {
                    monument.loadRelocatedTag(tag.getCompound("BlockEntityTag"), level.registryAccess());
                }
            }
            MonumentGestures.onRelocated((net.minecraft.server.level.ServerLevel) level, pos, monument);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        CompoundTag beTag = ItemDataUtil.getBlockEntityTagCopy(stack);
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
            ClientDist.run(() -> () ->
                    com.otectus.runic_gods.client.ClientPacketHooks.monumentHalo(godId, pos, random));
        }
        if (random.nextInt(12) != 0) return;
        ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.monumentAmbient(godId, pos));
    }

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
