package com.otectus.runic_gods.content;

import com.otectus.runic_gods.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.UUID;

public class MonumentBlockEntity extends BlockEntity {
    private UUID owner;
    private String godId;
    private long createdAtEpochMs;
    private boolean desecrated;
    private long lastAbilityUseEpochMs;

    public MonumentBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MONUMENT.get(), pos, state);
    }

    public UUID getOwner() {
        return owner;
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
        setChanged();
    }

    public String getGodId() {
        return godId;
    }

    public void setGodId(String godId) {
        this.godId = godId;
        setChanged();
    }

    public long getCreatedAtEpochMs() {
        return createdAtEpochMs;
    }

    public void setCreatedAtEpochMs(long createdAtEpochMs) {
        this.createdAtEpochMs = createdAtEpochMs;
        setChanged();
    }

    public boolean isDesecrated() {
        return desecrated;
    }

    public void setDesecrated(boolean desecrated) {
        this.desecrated = desecrated;
        setChanged();
    }

    public long getLastAbilityUseEpochMs() {
        return lastAbilityUseEpochMs;
    }

    public void setLastAbilityUseEpochMs(long lastAbilityUseEpochMs) {
        this.lastAbilityUseEpochMs = lastAbilityUseEpochMs;
        setChanged();
    }

    public boolean isAbilityOnCooldown(long cooldownSeconds) {
        if (lastAbilityUseEpochMs <= 0) return false;
        long elapsedMs = System.currentTimeMillis() - lastAbilityUseEpochMs;
        return elapsedMs < cooldownSeconds * 1000L;
    }

    public long getAbilityCooldownRemainingSeconds(long cooldownSeconds) {
        if (lastAbilityUseEpochMs <= 0) return 0;
        long elapsedMs = System.currentTimeMillis() - lastAbilityUseEpochMs;
        long remainingMs = (cooldownSeconds * 1000L) - elapsedMs;
        return Math.max(0, remainingMs / 1000L);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.hasUUID("Owner")) {
            owner = tag.getUUID("Owner");
        }
        if (tag.contains("GodId")) {
            godId = tag.getString("GodId");
        }
        if (tag.contains("CreatedAt")) {
            createdAtEpochMs = tag.getLong("CreatedAt");
        }
        desecrated = tag.getBoolean("Desecrated");
        if (tag.contains("LastAbilityUse")) {
            lastAbilityUseEpochMs = tag.getLong("LastAbilityUse");
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        if (godId != null) {
            tag.putString("GodId", godId);
        }
        if (createdAtEpochMs > 0L) {
            tag.putLong("CreatedAt", createdAtEpochMs);
        }
        tag.putBoolean("Desecrated", desecrated);
        if (lastAbilityUseEpochMs > 0L) {
            tag.putLong("LastAbilityUse", lastAbilityUseEpochMs);
        }
    }
}
