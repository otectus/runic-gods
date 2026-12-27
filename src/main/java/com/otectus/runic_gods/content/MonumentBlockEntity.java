package com.otectus.runic_gods.content;

import com.otectus.runic_gods.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class MonumentBlockEntity extends BlockEntity {

    public enum AccessMode {
        PRIVATE,
        FAITH,
        PARTY;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static AccessMode parse(String raw) {
            if (raw == null) return PRIVATE;
            for (AccessMode mode : values()) {
                if (mode.name().equalsIgnoreCase(raw)) return mode;
            }
            return PRIVATE;
        }
    }

    public static final int MAX_PARTY = 16;

    private UUID owner;
    private String ownerName = "";
    private String godId;
    private UUID monumentId;
    private UUID bindingId;
    private long createdAtEpochMs;
    private boolean desecrated;
    private AccessMode accessMode = AccessMode.PRIVATE;
    private final Set<UUID> party = new LinkedHashSet<>();
    private String displayRitual = "";
    private boolean halo;
    private int revision;

    public MonumentBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MONUMENT.get(), pos, state);
    }

    public void initialize(UUID owner, String ownerName, String godId, UUID monumentId,
                           @Nullable UUID bindingId, long createdAtEpochMs) {
        this.owner = owner;
        this.ownerName = ownerName == null ? "" : ownerName.substring(0, Math.min(64, ownerName.length()));
        this.godId = godId;
        this.monumentId = monumentId;
        this.bindingId = bindingId;
        this.createdAtEpochMs = createdAtEpochMs;
        this.accessMode = AccessMode.PRIVATE;
        this.party.clear();
        this.desecrated = false;
        this.displayRitual = "";
        this.halo = false;
        syncCarving();
        changed();
    }

    public void syncCarving() {
        if (level == null || level.isClientSide()) {
            return;
        }
        BlockState state = getBlockState();
        if (state.hasProperty(MonumentBlock.DEITY)) {
            MonumentDeity carved = MonumentDeity.of(godId);
            if (state.getValue(MonumentBlock.DEITY) != carved) {
                level.setBlock(worldPosition, state.setValue(MonumentBlock.DEITY, carved), 3);
            }
        }
    }

    public UUID getMonumentId() {
        if (monumentId == null) {
            monumentId = UUID.randomUUID();
            setChanged();
        }
        return monumentId;
    }

    public void setMonumentId(UUID monumentId) {
        this.monumentId = monumentId;
        changed();
    }

    @Nullable
    public UUID getBindingId() {
        return bindingId;
    }

    public void setBindingId(@Nullable UUID bindingId) {
        this.bindingId = bindingId;
        changed();
    }

    public int getRevision() {
        return revision;
    }

    public UUID getOwner() {
        return owner;
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
        changed();
    }

    public String getOwnerName() {
        return ownerName;
    }

    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName == null ? "" : ownerName.substring(0, Math.min(64, ownerName.length()));
        changed();
    }

    public AccessMode getAccessMode() {
        return accessMode;
    }

    public void setAccessMode(AccessMode accessMode) {
        this.accessMode = accessMode == null ? AccessMode.PRIVATE : accessMode;
        changed();
    }

    public Set<UUID> getParty() {
        return Collections.unmodifiableSet(party);
    }

    public boolean addPartyMember(UUID player) {
        if (player == null || party.size() >= MAX_PARTY || !party.add(player)) return false;
        changed();
        return true;
    }

    public boolean removePartyMember(UUID player) {
        if (!party.remove(player)) return false;
        changed();
        return true;
    }

    public boolean isOwner(UUID player) {
        return owner != null && owner.equals(player);
    }

    public String getGodId() {
        return godId;
    }

    public void setGodId(String godId) {
        this.godId = godId;
        syncCarving();
        changed();
    }

    public long getCreatedAtEpochMs() {
        return createdAtEpochMs;
    }

    public void setCreatedAtEpochMs(long createdAtEpochMs) {
        this.createdAtEpochMs = createdAtEpochMs;
        changed();
    }

    public boolean isDesecrated() {
        return desecrated;
    }

    public void setDesecrated(boolean desecrated) {
        this.desecrated = desecrated;
        changed();
    }

    public String getDisplayRitual() {
        return displayRitual;
    }

    public void setDisplayRitual(String ritual) {
        this.displayRitual = ritual == null ? "" : ritual;
        changed();
    }

    private void changed() {
        revision++;
        setChanged();
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    public void loadRelocatedTag(CompoundTag tag, HolderLookup.Provider registries) {
        loadAdditional(tag, registries);
        syncCarving();
        changed();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID("Owner")) {
            owner = tag.getUUID("Owner");
        }
        if (tag.contains("OwnerName", Tag.TAG_STRING)) {
            ownerName = tag.getString("OwnerName");
        }
        if (tag.contains("GodId", Tag.TAG_STRING)) {
            String rawGod = tag.getString("GodId");
            godId = rawGod.isEmpty() ? null : rawGod;
        }
        if (tag.hasUUID("MonumentId")) {
            monumentId = tag.getUUID("MonumentId");
        }
        if (tag.hasUUID("BindingId")) {
            bindingId = tag.getUUID("BindingId");
        }
        if (tag.contains("CreatedAt")) {
            createdAtEpochMs = tag.getLong("CreatedAt");
        }
        if (tag.contains("Access", Tag.TAG_STRING)) {
            accessMode = AccessMode.parse(tag.getString("Access"));
        }
        if (tag.contains("Party", Tag.TAG_LIST)) {
            party.clear();
            ListTag list = tag.getList("Party", Tag.TAG_INT_ARRAY);
            for (int i = 0; i < list.size() && party.size() < MAX_PARTY; i++) {
                party.add(NbtUtils.loadUUID(list.get(i)));
            }
        }
        if (tag.contains("DisplayRitual", Tag.TAG_STRING)) {
            displayRitual = tag.getString("DisplayRitual");
        }
        halo = tag.getBoolean("Halo");
        if (tag.contains("Revision", Tag.TAG_INT)) {
            revision = tag.getInt("Revision");
        }
        desecrated = tag.getBoolean("Desecrated");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writePublic(tag);
        if (bindingId != null) {
            tag.putUUID("BindingId", bindingId);
        }
        if (!party.isEmpty()) {
            ListTag list = new ListTag();
            for (UUID member : party) {
                list.add(NbtUtils.createUUID(member));
            }
            tag.put("Party", list);
        }
        if (createdAtEpochMs > 0L) {
            tag.putLong("CreatedAt", createdAtEpochMs);
        }
        tag.putInt("Revision", revision);
    }

    private void writePublic(CompoundTag tag) {
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        if (!ownerName.isEmpty()) {
            tag.putString("OwnerName", ownerName);
        }
        tag.putString("GodId", godId == null ? "" : godId);
        tag.putUUID("MonumentId", getMonumentId());
        tag.putString("Access", accessMode.name());
        tag.putString("DisplayRitual", displayRitual);
        tag.putBoolean("Desecrated", desecrated);
        if (halo) {
            tag.putBoolean("Halo", true);
        }
    }

    public boolean hasHalo() {
        return halo;
    }

    public void setHalo(boolean halo) {
        if (this.halo == halo) return;
        this.halo = halo;
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        writePublic(tag);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
