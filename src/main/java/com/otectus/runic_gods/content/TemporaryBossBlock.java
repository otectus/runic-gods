package com.otectus.runic_gods.content;

import com.otectus.runic_gods.boss.GodBossEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * A block a boss raises for the length of one fight. It never replaces anything
 * that is already there, it always carries an expiry, and the encounter
 * controller sweeps whatever is left when the fight ends, so an arena can never
 * be left griefed by a boss that got interrupted.
 */
public class TemporaryBossBlock extends Block {

    /**
     * Dimension -> live position -> owning boss. Only an index: the encounter
     * memory on the boss is what actually persists, and
     * {@link #reindex(ServerLevel, List, UUID)} rebuilds this from it on load.
     * Keyed by dimension because the same coordinates exist in every level.
     */
    private static final Map<ServerLevel, Map<BlockPos, UUID>> OWNERS = new WeakHashMap<>();

    /** Set while the fight itself takes a block back, so break rules do not fire. */
    private static boolean suppressBreakCallbacks;

    private final int defaultTtlTicks;

    public TemporaryBossBlock(Properties properties, int defaultTtlTicks) {
        super(properties);
        this.defaultTtlTicks = defaultTtlTicks;
    }

    /** Lifetime used when a caller passes no TTL of its own. */
    public int defaultTtlTicks() {
        return defaultTtlTicks;
    }

    /**
     * Raises {@code block} at {@code pos} on the boss's behalf. Air only - not
     * grass, not fluid, nothing that would have to be put back - and only over
     * a floor. Nothing is destroyed, so nothing has to be restored.
     *
     * @return true when the block was placed and recorded
     */
    public static boolean place(ServerLevel level, BlockPos pos, Block block, int ttlTicks,
                                GodBossEntity owner) {
        if (!(block instanceof TemporaryBossBlock) || !level.hasChunkAt(pos) || !level.isInWorldBounds(pos)
                || !owner.getEncounterController().targeting().inside(net.minecraft.world.phys.Vec3.atCenterOf(pos))
                || owner.getEncounterController().memory().tempBlocks().size() >= 256) return false;
        if (!level.getBlockState(pos).isAir()) return false;
        if (level.getBlockState(pos.below()).isAir()) return false;
        if (!level.setBlock(pos, block.defaultBlockState(), 3)) return false;

        BlockPos placed = pos.immutable();
        int ttl = ttlTicks > 0 ? ttlTicks
                : (block instanceof TemporaryBossBlock temp ? temp.defaultTtlTicks() : 0);
        level.scheduleTick(placed, block, Math.max(1, Math.min(1200, ttl)));
        owner.getEncounterController().memory().recordTempBlock(level.dimension(), placed);
        OWNERS.computeIfAbsent(level, k -> new HashMap<>())
                .put(placed, owner.getUUID());
        return true;
    }

    /**
     * The boss that raised this block, or null. Only the recorded owner counts:
     * guessing at the nearest boss would hand one fight's block to another.
     */
    @Nullable
    public static GodBossEntity ownerOf(ServerLevel level, BlockPos pos) {
        Map<BlockPos, UUID> perDimension = OWNERS.get(level);
        if (perDimension == null) return null;
        UUID id = perDimension.get(pos);
        if (id == null) return null;
        return level.getEntity(id) instanceof GodBossEntity recorded ? recorded : null;
    }

    /**
     * Rebuilds the owner index for one fight from its saved positions. Called
     * when a boss loads, so a restart does not orphan the blocks it left behind.
     */
    public static void reindex(ServerLevel level, List<BlockPos> positions, UUID ownerId) {
        if (positions.isEmpty()) return;
        Map<BlockPos, UUID> perDimension =
                OWNERS.computeIfAbsent(level, k -> new HashMap<>());
        for (BlockPos pos : positions) {
            perDimension.put(pos.immutable(), ownerId);
        }
    }

    /** Takes a block back without letting the break rules treat it as a player kill. */
    public static void clear(ServerLevel level, BlockPos pos) {
        // Unloaded blocks retain their scheduled expiry. Cleanup must never load a chunk.
        if (level.hasChunkAt(pos) && level.getBlockState(pos).getBlock() instanceof TemporaryBossBlock) {
            suppressBreakCallbacks = true;
            try {
                level.removeBlock(pos, false);
            } finally {
                suppressBreakCallbacks = false;
            }
        }
        forget(level, pos);
    }

    /** Drops one position from the owner index. */
    private static void forget(ServerLevel level, BlockPos pos) {
        Map<BlockPos, UUID> perDimension = OWNERS.get(level);
        if (perDimension == null) return;
        perDimension.remove(pos);
        if (perDimension.isEmpty()) OWNERS.remove(level);
    }

    /** True while the fight is reclaiming a block rather than a player breaking one. */
    protected static boolean callbacksSuppressed() {
        return suppressBreakCallbacks;
    }

    /** The scheduled tick is the expiry: the block simply goes away again. */
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        clear(level, pos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                         boolean isMoving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            forget(serverLevel, pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
