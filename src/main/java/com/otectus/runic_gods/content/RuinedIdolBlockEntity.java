package com.otectus.runic_gods.content;

import com.otectus.runic_gods.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

/**
 * Block entity for ruined idol blocks.
 * Stores information about the original monument before desecration.
 */
public class RuinedIdolBlockEntity extends BlockEntity {

    private UUID originalOwner;
    private String originalOwnerName = "";
    private String originalGodId;
    private long desecrationTimeMs;

    public RuinedIdolBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RUINED_IDOL.get(), pos, state);
    }

    public UUID getOriginalOwner() {
        return originalOwner;
    }

    public void setOriginalOwner(UUID originalOwner) {
        this.originalOwner = originalOwner;
        setChanged();
    }

    public String getOriginalOwnerName() {
        return originalOwnerName;
    }

    public void setOriginalOwnerName(String name) {
        this.originalOwnerName = name == null ? "" : name.substring(0, Math.min(64, name.length()));
        setChanged();
    }

    public String getOriginalGodId() {
        return originalGodId;
    }

    public void setOriginalGodId(String originalGodId) {
        this.originalGodId = originalGodId;
        setChanged();
    }

    public long getDesecrationTimeMs() {
        return desecrationTimeMs;
    }

    public void setDesecrationTimeMs(long desecrationTimeMs) {
        this.desecrationTimeMs = desecrationTimeMs;
        setChanged();
    }

    /**
     * Initialize from a monument block entity during desecration.
     */
    public void initFromMonument(MonumentBlockEntity monument) {
        this.originalOwner = monument.getOwner();
        this.originalGodId = monument.getGodId();
        this.desecrationTimeMs = System.currentTimeMillis();
        setChanged();
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.hasUUID("OriginalOwner")) {
            originalOwner = tag.getUUID("OriginalOwner");
        }
        if (tag.contains("OriginalGodId")) {
            originalGodId = tag.getString("OriginalGodId");
        }
        if (tag.contains("DesecrationTime")) {
            desecrationTimeMs = tag.getLong("DesecrationTime");
        }
        originalOwnerName = tag.getString("OriginalOwnerName");
    }

    /** What any passer-by may know: whose idol it was and to which god. Sent to watching clients. */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        if (originalOwner != null) tag.putUUID("OriginalOwner", originalOwner);
        if (originalGodId != null) tag.putString("OriginalGodId", originalGodId);
        if (!originalOwnerName.isEmpty()) tag.putString("OriginalOwnerName", originalOwnerName);
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (originalOwner != null) {
            tag.putUUID("OriginalOwner", originalOwner);
        }
        if (originalGodId != null) {
            tag.putString("OriginalGodId", originalGodId);
        }
        if (desecrationTimeMs > 0L) {
            tag.putLong("DesecrationTime", desecrationTimeMs);
        }
        if (!originalOwnerName.isEmpty()) {
            tag.putString("OriginalOwnerName", originalOwnerName);
        }
    }
}
