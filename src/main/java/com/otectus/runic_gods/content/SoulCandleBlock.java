package com.otectus.runic_gods.content;

import com.otectus.runic_gods.boss.ability.profile.DeathProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Mortyss's candle. Breaking one is the counterplay to the death mark, so the
 * block itself reports its own destruction back to the fight.
 */
public class SoulCandleBlock extends TemporaryBossBlock {

    public SoulCandleBlock(Properties properties, int defaultTtlTicks) {
        super(properties, defaultTtlTicks);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                         boolean isMoving) {
        if (!state.is(newState.getBlock()) && !callbacksSuppressed()
                && level instanceof ServerLevel serverLevel) {
            DeathProfile.onCandleBroken(serverLevel, pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
