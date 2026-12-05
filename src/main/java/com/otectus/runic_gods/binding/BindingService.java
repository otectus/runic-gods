package com.otectus.runic_gods.binding;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.animation.PlayerAnimationType;
import com.otectus.runic_gods.capability.BlessingState;
import com.otectus.runic_gods.capability.CapabilityHandler;
import com.otectus.runic_gods.capability.PlayerDivinityCapability;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import com.otectus.runic_gods.compat.RunicGodsEvents;
import com.otectus.runic_gods.config.RunicGodsConfig;
import com.otectus.runic_gods.content.MonumentBlock;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.content.RuneItem;
import com.otectus.runic_gods.data.GodDefinition;
import com.otectus.runic_gods.data.RunicGodsDataManager;
import com.otectus.runic_gods.network.DivineVfxPacket;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.network.PlayerAnimationPacket;
import com.otectus.runic_gods.registry.ModBlocks;
import com.otectus.runic_gods.worship.FaithClock;
import com.otectus.runic_gods.worship.WorshipCause;
import com.otectus.runic_gods.worship.WorshipRequest;
import com.otectus.runic_gods.worship.WorshipResult;
import com.otectus.runic_gods.worship.WorshipService;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The one transaction that turns an armor stand and a bound rune into a
 * monument and a binding.
 *
 * The order is fixed and every step before the commit is a refusal that costs
 * nothing: validate the actor, the rune, the faith state and the stand; pick and
 * validate a position; raise the monument and let protection mods veto it;
 * commit the binding; and only then spend the rune and the stand. A refusal
 * after the block went down puts back exactly the block that was there.
 *
 * Both Forge interaction routes - the precise-hit event the vanilla client
 * actually sends for an armor stand, and the item hook a plain interact packet
 * reaches - land here, and a guard keyed on player, stand and tick keeps a
 * doubled packet from committing twice.
 */
public final class BindingService {

    /** Why a binding did not happen. Each maps to one localized message. */
    public enum Failure {
        DISABLED,
        SPECTATOR,
        GAME_MODE,
        NO_RUNE,
        RUNE_UNBOUND,
        RUNE_CORRUPT,
        UNKNOWN_GOD,
        NO_CAPABILITY,
        ALREADY_BOUND,
        MISSING_DEITY,
        COOLDOWN,
        IN_TRIAL,
        REPLACEMENT_DISABLED,
        STAND_GONE,
        STAND_MARKER,
        STAND_INVULNERABLE,
        STAND_EQUIPPED,
        TOO_FAR,
        NO_POSITION,
        PROTECTED,
        PLACEMENT_FAILED,
        REJECTED,
        DUPLICATE;

        public String key() {
            return "runic_gods.binding.fail." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** What a binding attempt did. A success names the monument it raised. */
    public record Outcome(boolean success, @Nullable Failure failure, Component message,
                          @Nullable BlockPos monumentPos, boolean replacement) {
        static Outcome fail(Failure failure, Object... args) {
            return new Outcome(false, failure, Component.translatable(failure.key(), args), null, false);
        }

        static Outcome fail(Failure failure, Component message) {
            return new Outcome(false, failure, message, null, false);
        }
    }

    /** Squared reach for the stand, generous enough for the precise-hit route. */
    private static final double MAX_REACH_SQ = 8.0 * 8.0;

    /** Player|stand -> game tick of the last committed attempt. */
    private static final Map<String, Long> RECENT = new ConcurrentHashMap<>();

    private BindingService() {
    }

    /**
     * Attempts a binding with the rune in {@code hand} on {@code stand}.
     * Server thread only.
     */
    public static Outcome bind(ServerPlayer player, ArmorStand stand, InteractionHand hand) {
        long tick = player.serverLevel().getGameTime();
        String guardKey = player.getUUID() + "|" + stand.getUUID();
        Long last = RECENT.get(guardKey);
        if (last != null && tick - last <= 2L) {
            // The same click arriving over both interaction routes.
            return new Outcome(false, Failure.DUPLICATE, Component.empty(), null, false);
        }
        RECENT.entrySet().removeIf(entry -> tick - entry.getValue() > 40L);

        Outcome outcome = attempt(player, stand, hand);
        if (outcome.success() || outcome.failure() != Failure.DUPLICATE) {
            RECENT.put(guardKey, tick);
        }
        return outcome;
    }

    private static Outcome attempt(ServerPlayer player, ArmorStand stand, InteractionHand hand) {
        if (!bindingEnabled()) {
            return Outcome.fail(Failure.DISABLED);
        }
        if (player.isSpectator()) {
            return Outcome.fail(Failure.SPECTATOR);
        }
        if (!player.mayBuild()) {
            return Outcome.fail(Failure.GAME_MODE);
        }

        ItemStack rune = player.getItemInHand(hand);
        if (!(rune.getItem() instanceof RuneItem)) {
            return Outcome.fail(Failure.NO_RUNE);
        }
        Optional<ResourceLocation> godIdOpt = RuneItem.getGodId(rune);
        if (godIdOpt.isEmpty()) {
            return RuneItem.hasGodIdTag(rune)
                    ? Outcome.fail(Failure.RUNE_CORRUPT, RuneItem.rawGodId(rune))
                    : Outcome.fail(Failure.RUNE_UNBOUND);
        }
        ResourceLocation godId = godIdOpt.get();
        GodDefinition god = RunicGodsDataManager.getGods().get(godId);
        if (god == null) {
            return Outcome.fail(Failure.UNKNOWN_GOD, godId.toString());
        }

        Optional<PlayerDivinityData> dataOpt = PlayerDivinityCapability.get(player);
        if (dataOpt.isEmpty()) {
            RunicGodsMod.LOGGER.error("Player {} has no divinity capability", player.getName().getString());
            return Outcome.fail(Failure.NO_CAPABILITY);
        }
        PlayerDivinityData data = dataOpt.get();

        // Settle first so an elapsed cooldown or a lapsed state is current.
        WorshipService.settle(player, WorshipCause.BINDING);
        boolean replacement;
        Outcome eligibility = eligibility(player, data, godId);
        if (eligibility != null) {
            return eligibility;
        }
        replacement = godId.toString().equals(data.getChosenGodId());

        Outcome standCheck = checkStand(player, stand);
        if (standCheck != null) {
            return standCheck;
        }

        ServerLevel level = player.serverLevel();
        BlockPos pos = findPosition(level, player, stand);
        if (pos == null) {
            return Outcome.fail(Failure.NO_POSITION);
        }
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, Direction.UP, rune)) {
            return Outcome.fail(Failure.PROTECTED);
        }

        // --- Raise the monument. Everything from here can be rolled back. ---
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        BlockState monumentState = MonumentBlock.stateFor(godId, player.getDirection().getOpposite());
        if (!level.setBlock(pos, monumentState, 3)
                || !(level.getBlockEntity(pos) instanceof MonumentBlockEntity monument)) {
            snapshot.restore(true, false);
            return Outcome.fail(Failure.PLACEMENT_FAILED);
        }

        // Claim and protection mods veto placements through this event.
        if (ForgeEventFactory.onBlockPlace(player, snapshot, Direction.UP)) {
            snapshot.restore(true, false);
            return Outcome.fail(Failure.PROTECTED);
        }

        UUID bindingId = UUID.randomUUID();
        monument.initialize(player.getUUID(), player.getGameProfile().getName(), godId.toString(),
                UUID.randomUUID(), bindingId, System.currentTimeMillis());

        // --- Commit the binding. A refusal puts the original block back. ---
        if (!replacement) {
            WorshipResult result = WorshipService.submit(
                    WorshipRequest.bind(player, WorshipCause.BINDING, godId.toString()));
            if (!result.accepted()) {
                snapshot.restore(true, false);
                return Outcome.fail(Failure.REJECTED, result.rejection()
                        .map(rejection -> rejection.message())
                        .orElse(Component.translatable(Failure.REJECTED.key())));
            }
        }
        data.setHomeMonument(new PlayerDivinityData.HomeMonument(monument.getMonumentId(),
                level.dimension().location().toString(), pos.immutable(), bindingId));

        // --- Spend the rune and the stand, now that the binding exists. ---
        if (!player.getAbilities().instabuild) {
            rune.shrink(1);
        }
        stand.discard();

        CapabilityHandler.syncToClient(player);
        if (!replacement) {
            MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.PlayerBoundEvent(player, god));
        }
        MinecraftForge.EVENT_BUS.post(new RunicGodsEvents.MonumentRaisedEvent(player, god, pos.immutable(),
                level.dimension(), replacement));

        Component name = Component.literal(god.displayName());
        player.sendSystemMessage(Component.translatable(replacement
                        ? "runic_gods.binding.replaced" : "runic_gods.binding.success", name)
                .withStyle(style -> style.withColor(0xFFD700)));
        player.sendSystemMessage(Component.translatable("runic_gods.binding.hint")
                .withStyle(ChatFormatting.GRAY));

        ModNetwork.sendToPlayer(player, new DivineVfxPacket(
                DivineVfxPacket.VfxType.BINDING_COMPLETE,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                god.divineDomain(), replacement ? 0 : 1));
        ModNetwork.sendToTrackingAndSelf(player, new PlayerAnimationPacket(
                player.getUUID(), PlayerAnimationType.BINDING_CEREMONY, PlayerAnimationPacket.Action.PLAY));

        RunicGodsMod.LOGGER.info("Player {} {} {} at {} in {}", player.getName().getString(),
                replacement ? "raised a replacement monument for" : "bound to", godId, pos,
                level.dimension().location());
        return new Outcome(true, null, Component.empty(), pos.immutable(), replacement);
    }

    /** Null when the player may bind to {@code godId} right now, else the reason not. */
    @Nullable
    private static Outcome eligibility(ServerPlayer player, PlayerDivinityData data, ResourceLocation godId) {
        if (data.isInApostasyTrial()) {
            return Outcome.fail(Failure.IN_TRIAL);
        }
        BlessingState state = data.getBlessingState();
        if (state == BlessingState.UNBOUND) {
            return null;
        }
        if (state == BlessingState.UNBOUND_COOLDOWN) {
            long remainingMs = FaithClock.faithCooldownRemainingMs(player, data);
            return remainingMs > 0L
                    ? Outcome.fail(Failure.COOLDOWN, FaithClock.describe(remainingMs))
                    : null;
        }
        boolean sameGod = godId.toString().equals(data.getChosenGodId());
        if (sameGod) {
            // A destroyed or distant monument is replaced, not abandoned: no scar,
            // no favor change, the same binding.
            return replacementAllowed() ? null : Outcome.fail(Failure.REPLACEMENT_DISABLED);
        }
        if (state == BlessingState.MISSING_DEITY) {
            return Outcome.fail(Failure.MISSING_DEITY);
        }
        return Outcome.fail(Failure.ALREADY_BOUND);
    }

    /**
     * Every binding prerequisite for this player, in the order a binding
     * checks them, without binding anything: the mod version, the rune in
     * hand and the god it names, the player's state, the nearest armor stand
     * and the block the monument would take. For an operator helping someone.
     */
    public static List<Component> diagnose(ServerPlayer player) {
        List<Component> lines = new java.util.ArrayList<>();
        String version = net.minecraftforge.fml.ModList.get().getModContainerById(RunicGodsMod.MODID)
                .map(container -> container.getModInfo().getVersion().toString()).orElse("?");
        lines.add(Component.translatable("runic_gods.diagnose.version", version, bindingEnabled()
                ? Component.translatable("runic_gods.status.yes") : Component.translatable("runic_gods.status.no")));
        ItemStack rune = ItemStack.EMPTY;
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).getItem() instanceof RuneItem) {
                rune = player.getItemInHand(hand);
                break;
            }
        }
        if (rune.isEmpty()) {
            lines.add(Component.translatable(Failure.NO_RUNE.key()).withStyle(ChatFormatting.RED));
        } else {
            Optional<ResourceLocation> godId = RuneItem.getGodId(rune);
            if (godId.isEmpty()) {
                lines.add(Component.translatable(RuneItem.hasGodIdTag(rune) ? Failure.RUNE_CORRUPT.key()
                        : Failure.RUNE_UNBOUND.key(), RuneItem.rawGodId(rune)).withStyle(ChatFormatting.RED));
            } else {
                GodDefinition god = RunicGodsDataManager.getGods().get(godId.get());
                lines.add(god == null
                        ? Component.translatable(Failure.UNKNOWN_GOD.key(), godId.get().toString()).withStyle(ChatFormatting.RED)
                        : Component.translatable("runic_gods.diagnose.rune", god.displayName(), godId.get().toString()));
                PlayerDivinityData data = PlayerDivinityCapability.getOrCreate(player);
                Outcome eligibility = eligibility(player, data, godId.get());
                lines.add(eligibility == null ? Component.translatable("runic_gods.diagnose.player_ok")
                        : eligibility.message().copy().withStyle(ChatFormatting.RED));
            }
        }
        lines.add(Component.translatable("runic_gods.diagnose.player_state", String.valueOf(
                PlayerDivinityCapability.getOrCreate(player).getChosenGodId()),
                PlayerDivinityCapability.getOrCreate(player).getBlessingState().name(),
                player.gameMode.getGameModeForPlayer().getName()));
        ArmorStand nearest = null;
        for (ArmorStand stand : player.level().getEntitiesOfClass(ArmorStand.class, player.getBoundingBox().inflate(6))) {
            if (nearest == null || stand.distanceToSqr(player) < nearest.distanceToSqr(player)) nearest = stand;
        }
        if (nearest == null) {
            lines.add(Component.translatable("runic_gods.diagnose.no_stand").withStyle(ChatFormatting.RED));
            return lines;
        }
        Outcome stand = checkStand(player, nearest);
        lines.add(stand == null ? Component.translatable("runic_gods.diagnose.stand_ok", nearest.blockPosition().toShortString())
                : stand.message().copy().withStyle(ChatFormatting.RED));
        BlockPos pos = findPosition(player.serverLevel(), player, nearest);
        if (pos == null) {
            lines.add(Component.translatable(Failure.NO_POSITION.key()).withStyle(ChatFormatting.RED));
        } else {
            boolean allowed = player.serverLevel().mayInteract(player, pos) && player.mayUseItemAt(pos, Direction.UP, rune);
            lines.add(allowed ? Component.translatable("runic_gods.diagnose.place_ok", pos.toShortString())
                    : Component.translatable(Failure.PROTECTED.key()).withStyle(ChatFormatting.RED));
        }
        return lines;
    }

    /** Null when the stand can become a monument, else the reason not. */
    @Nullable
    private static Outcome checkStand(ServerPlayer player, ArmorStand stand) {
        if (stand.isRemoved() || !stand.isAlive() || stand.level() != player.level()) {
            return Outcome.fail(Failure.STAND_GONE);
        }
        if (stand.isMarker()) {
            return Outcome.fail(Failure.STAND_MARKER);
        }
        if (stand.isInvulnerable()) {
            return Outcome.fail(Failure.STAND_INVULNERABLE);
        }
        if (hasEquipment(stand)) {
            return Outcome.fail(Failure.STAND_EQUIPPED);
        }
        if (player.distanceToSqr(stand) > MAX_REACH_SQ) {
            return Outcome.fail(Failure.TOO_FAR);
        }
        return null;
    }

    /** True when any of the stand's six slots holds something the player would lose. */
    public static boolean hasEquipment(ArmorStand stand) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (!stand.getItemBySlot(slot).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /**
     * The stand's own block, else the one above it. A candidate must be inside
     * the world and border, loaded, empty of fluid, replaceable, standing on
     * something solid, and clear of the player and of every entity but the stand.
     */
    @Nullable
    static BlockPos findPosition(ServerLevel level, ServerPlayer player, ArmorStand stand) {
        BlockPos base = stand.blockPosition();
        for (BlockPos candidate : List.of(base, base.above())) {
            if (canPlace(level, player, stand, candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean canPlace(ServerLevel level, ServerPlayer player, ArmorStand stand, BlockPos pos) {
        if (!level.isInWorldBounds(pos) || !level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (!state.getFluidState().isEmpty()) {
            return false;
        }
        if (!state.isAir() && !state.canBeReplaced()) {
            return false;
        }
        BlockPos below = pos.below();
        if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
            return false;
        }
        AABB box = new AABB(pos);
        if (player.getBoundingBox().intersects(box)) {
            return false;
        }
        for (Entity other : level.getEntities(stand, box)) {
            if (other.blocksBuilding && !other.isSpectator()) {
                return false;
            }
        }
        return true;
    }

    private static boolean bindingEnabled() {
        try {
            return RunicGodsConfig.SERVER.bindingEnabled.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static boolean replacementAllowed() {
        try {
            return RunicGodsConfig.SERVER.allowReplacementMonuments.get();
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** Server stop: a guard entry cannot outlive the world it was written in. */
    public static void clear() {
        RECENT.clear();
    }
}
