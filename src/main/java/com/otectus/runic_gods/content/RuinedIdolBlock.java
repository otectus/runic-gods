package com.otectus.runic_gods.content;

import com.otectus.runic_gods.util.ClientDist;

import com.otectus.runic_gods.registry.ModBlockEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * A ruined idol block - the result of a desecrated monument after apostasy.
 * Cannot be used for prayer, only serves as a grim reminder.
 */
public class RuinedIdolBlock extends Block implements EntityBlock {

    public RuinedIdolBlock(Properties properties) {
        super(properties);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return ModBlockEntities.RUINED_IDOL.get().create(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        return handleUse(level, pos, player, InteractionHand.MAIN_HAND);
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
                                                                  BlockPos pos, Player player, InteractionHand hand,
                                                                  BlockHitResult hit) {
        handleUse(level, pos, player, hand);
        return level.isClientSide()
                ? net.minecraft.world.ItemInteractionResult.SUCCESS
                : net.minecraft.world.ItemInteractionResult.CONSUME;
    }

    private InteractionResult handleUse(Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.FAIL;
        }

        // Cannot pray at a ruined idol; its own former worshipper may Return through it.
        if (level.getBlockEntity(pos) instanceof RuinedIdolBlockEntity ruinedIdol) {
            if (hand == InteractionHand.MAIN_HAND && serverPlayer.isShiftKeyDown()
                    && serverPlayer.getMainHandItem().isEmpty()
                    && serverPlayer.getUUID().equals(ruinedIdol.getOriginalOwner())
                    && level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                com.otectus.runic_gods.apostasy.FaithReturn.gesture(serverPlayer, serverLevel, ruinedIdol);
                return InteractionResult.CONSUME;
            }
            String godId = ruinedIdol.getOriginalGodId();
            if (godId != null) {
                serverPlayer.sendSystemMessage(Component.translatable("runic_gods.ruined_idol.abandoned",
                        com.otectus.runic_gods.apostasy.ApostasyHandler.displayName(godId)));
                if (serverPlayer.getUUID().equals(ruinedIdol.getOriginalOwner())) {
                    serverPlayer.sendSystemMessage(Component.translatable("runic_gods.ruined_idol.return_hint")
                            .withStyle(ChatFormatting.GRAY));
                }
            } else {
                serverPlayer.sendSystemMessage(Component.translatable("runic_gods.ruined_idol.message"));
            }
        } else {
            serverPlayer.sendSystemMessage(Component.translatable("runic_gods.ruined_idol.message"));
        }

        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("runic_gods.ruined_idol.tooltip")
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("runic_gods.ruined_idol.tooltip2")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        // Ambience: the client hook applies the monument-ambience and ambient switches, the tier and the budget.
        ClientDist.run(() -> () ->
                com.otectus.runic_gods.client.ClientPacketHooks.idolAmbient(pos, random));
    }
}
