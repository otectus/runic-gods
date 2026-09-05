package com.otectus.runic_gods.content;

import com.otectus.runic_gods.boss.GodBossEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A block a boss raises for the length of one fight. It never replaces anything
 * that is already there, it always carries an expiry, and the encounter
 * controller sweeps whatever is left when the fight ends, so an arena can never
 * be left griefed by a boss that got interrupted.
 */
public class TemporaryBossBlock extends Block {

    /** Live position -> owning boss, so a broken block can find the fight it belongs to. */
    private static final Map<BlockPos, UUID> OWNERS = new HashMap<>();
    /** How far a block looks for its boss when the owner map was lost to a reload. */
    private static final double OWNER_SEARCH_RADIUS = 48.0;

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
     * Raises {@code block} at {@code pos} on the boss's behalf. Refuses any spot
     * that already holds something or that has no floor under it.
     *
     * @return true when the block was placed and recorded
     */
    public static boolean place(ServerLevel level, BlockPos pos, Block block, int ttlTicks,
                                GodBossEntity owner) {
        if (!level.getBlockState(pos).canBeReplaced()) return false;
        if (level.getBlockState(pos.below()).isAir()) return false;
        if (!level.setBlock(pos, block.defaultBlockState(), 3)) return false;

        BlockPos placed = pos.immutable();
        int ttl = ttlTicks > 0 ? ttlTicks
                : (block instanceof TemporaryBossBlock temp ? temp.defaultTtlTicks() : 0);
        if (ttl > 0) {
            level.scheduleTick(placed, block, ttl);
        }
        owner.getEncounterController().memory().tempBlocks().add(placed);
        OWNERS.put(placed, owner.getUUID());
        return true;
    }

    /** The boss that raised this block, by record or by proximity. */
    @Nullable
    public static GodBossEntity ownerOf(ServerLevel level, BlockPos pos) {
        UUID id = OWNERS.get(pos);
        if (id != null && level.getEntity(id) instanceof GodBossEntity recorded) {
            return recorded;
        }
        List<GodBossEntity> nearby = level.getEntitiesOfClass(GodBossEntity.class,
                new AABB(pos).inflate(OWNER_SEARCH_RADIUS), GodBossEntity::isAlive);
        GodBossEntity closest = null;
        double bestSq = Double.MAX_VALUE;
        for (GodBossEntity boss : nearby) {
            double distSq = boss.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            if (distSq < bestSq) {
                bestSq = distSq;
                closest = boss;
            }
        }
        return closest;
    }

    /** Takes a block back without letting the break rules treat it as a player kill. */
    public static void clear(ServerLevel level, BlockPos pos) {
        if (level.getBlockState(pos).getBlock() instanceof TemporaryBossBlock) {
            suppressBreakCallbacks = true;
            try {
                level.removeBlock(pos, false);
            } finally {
                suppressBreakCallbacks = false;
            }
        }
        OWNERS.remove(pos);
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
        if (!state.is(newState.getBlock())) {
            OWNERS.remove(pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
