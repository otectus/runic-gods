package com.otectus.runic_gods.apostasy;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.CapabilityHandler;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.content.RuinedIdolBlockEntity;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.monument.PendingConfirmation;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Return: the reconciliation path to a former patron. The player who left a
 * god sneak-uses their own ruined idol with an empty hand, reads what the
 * Return will do, and confirms: the idol becomes their monument again, they
 * are bound to that god at the start of the path with no new cooldown, any
 * latent curse ends, and the scars that god gave them stop costing anything
 * (they stay as marks). A Return never charges the departure again.
 */
public final class FaithReturn {

    private FaithReturn() {
    }

    /** The idol's identity for the preview: changing or replacing it invalidates a pending Return. */
    public static PendingConfirmation.MonumentToken token(ServerLevel level, RuinedIdolBlockEntity idol) {
        String seed = "idol:" + idol.getOriginalGodId() + ":" + idol.getOriginalOwner() + ":" + idol.getDesecrationTimeMs();
        return new PendingConfirmation.MonumentToken(level.dimension().location().toString(), idol.getBlockPos(),
                UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8)));
    }

    /** @return why this player may not return through this idol, or null when they may */
    @Nullable
    public static Component refusal(ServerPlayer player, RuinedIdolBlockEntity idol) {
        if (!RunicGodsConfig.SERVER.returnEnabled.get()) {
            return Component.translatable("runic_gods.return.disabled");
        }
        if (idol.getOriginalOwner() == null || !idol.getOriginalOwner().equals(player.getUUID())) {
            return Component.translatable("runic_gods.return.not_yours");
        }
        GodDefinition god = ApostasyHandler.resolveGod(idol.getOriginalGodId());
        if (god == null) {
            return Component.translatable("runic_gods.return.god_missing", String.valueOf(idol.getOriginalGodId()));
        }
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        if (data.isInApostasyTrial() || data.getTrial() != null) {
            return Component.translatable("runic_gods.apostasy.already_in_trial");
        }
        if (data.isBound()) {
            return Component.translatable("runic_gods.return.bound_elsewhere",
                    ApostasyHandler.displayName(data.getChosenGodId()), god.displayName());
        }
        return null;
    }

    /** First use previews, a second within the confirmation window commits. */
    public static void gesture(ServerPlayer player, ServerLevel level, RuinedIdolBlockEntity idol) {
        PendingConfirmation.MonumentToken token = token(level, idol);
        Component refused = refusal(player, idol);
        if (refused != null) {
            PendingConfirmation.cancel(player, token, PendingConfirmation.Action.RETURN);
            player.sendSystemMessage(refused.copy().withStyle(ChatFormatting.RED));
            return;
        }
        GodDefinition god = ApostasyHandler.resolveGod(idol.getOriginalGodId());
        if (!PendingConfirmation.confirm(player, token, PendingConfirmation.Action.RETURN, god.id().toString())) {
            PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
            player.sendSystemMessage(Component.translatable("runic_gods.return.preview", god.displayName())
                    .withStyle(ChatFormatting.GOLD));
            player.sendSystemMessage(Component.translatable("runic_gods.return.preview.terms",
                    data.getScarData().getScars().stream().filter(scar -> scar.active()
                            && god.id().equals(com.otectus.runic_gods.util.RunicIds.tryResolve(scar.sourceGodId(),
                            RunicGodsMod.MODID).orElse(null))).count()).withStyle(ChatFormatting.GRAY));
            player.sendSystemMessage(Component.translatable("runic_gods.monument.confirm_hint")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        commit(player, level, idol.getBlockPos(), idol, god);
    }

    /** Performs the Return. @return whether the player is bound again */
    public static boolean commit(ServerPlayer player, ServerLevel level, BlockPos pos, RuinedIdolBlockEntity idol,
                                 GodDefinition god) {
        if (refusal(player, idol) != null) {
            return false;
        }
        // The idol becomes the monument it was, if the land still allows a block there.
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        BlockState monumentState = MonumentBlock.stateFor(god.id(), player.getDirection().getOpposite());
        if (!level.setBlock(pos, monumentState, 3)
                || !(level.getBlockEntity(pos) instanceof MonumentBlockEntity monument)) {
            snapshot.restore(true, false);
            player.sendSystemMessage(Component.translatable("runic_gods.return.failed").withStyle(ChatFormatting.RED));
            return false;
        }
        if (ForgeEventFactory.onBlockPlace(player, snapshot, Direction.UP)) {
            snapshot.restore(true, false);
            player.sendSystemMessage(Component.translatable("runic_gods.return.failed").withStyle(ChatFormatting.RED));
            return false;
        }
        UUID bindingId = UUID.randomUUID();
        monument.initialize(player.getUUID(), player.getGameProfile().getName(), god.id().toString(),
                UUID.randomUUID(), bindingId, System.currentTimeMillis());

        // The binding waives the cooldown a fresh rune would wait out; then any curse ends.
        WorshipResult result = WorshipService.submit(
                WorshipRequest.bind(player, WorshipCause.RECONCILIATION, god.id().toString()));
        if (!result.accepted()) {
            snapshot.restore(true, false);
            result.rejection().ifPresent(rejection -> player.sendSystemMessage(rejection.message()));
            return false;
        }
        LatentCurseManager.endCurse(player, WorshipCause.RECONCILIATION);
        PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
        int cleansed = data.getScarData().cleanseFrom(god.id().toString());
        ScarEffectHandler.recomputeScarEffects(player);
        data.setHomeMonument(new PlayerDivinityData.HomeMonument(monument.getMonumentId(),
                level.dimension().location().toString(), pos.immutable(), bindingId));
        CapabilityHandler.syncToClient(player);

        MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.PlayerBoundEvent(player, god));
        MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.FaithReturnEvent(player, god.id().toString(), cleansed));
        player.sendSystemMessage(Component.translatable("runic_gods.return.done", god.displayName(), cleansed)
                .withStyle(style -> style.withColor(0xFFD700)));
        RunicGodsMod.LOGGER.info("Player {} returned to {} at {}, {} scar(s) cleansed",
                player.getName().getString(), god.id(), pos, cleansed);
        return true;
    }
}
