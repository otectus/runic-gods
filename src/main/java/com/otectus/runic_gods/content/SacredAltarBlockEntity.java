package com.otectus.runic_gods.content;

import com.otectus.runic_gods.registry.ModBlockEntities;
import com.otectus.runic_gods.site.SacredSiteRegistry;
import com.otectus.runic_gods.site.SacredSiteService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Persistent identity and metadata for a Sacred Altar (NeoForge 1.21.1).
 */
public class SacredAltarBlockEntity extends BlockEntity {

    @Nullable
    private UUID siteId;
    @Nullable
    private String godId;
    private SacredSiteRegistry.SiteKind siteKind = SacredSiteRegistry.SiteKind.SHRINE;
    private String siteName = "";
    private boolean caretakerSpawned;
    private boolean registeredInWorld;

    public SacredAltarBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SACRED_ALTAR.get(), pos, state);
    }

    public void configure(String godId, SacredSiteRegistry.SiteKind kind, String siteName) {
        this.godId = godId;
        this.siteKind = kind == null ? SacredSiteRegistry.SiteKind.SHRINE : kind;
        this.siteName = siteName == null ? "" : siteName;
        if (this.siteId == null) {
            this.siteId = UUID.randomUUID();
        }
        syncDeityProperty();
        changed();
    }

    public UUID getOrCreateSiteId() {
        if (siteId == null) {
            siteId = UUID.randomUUID();
            setChanged();
        }
        return siteId;
    }

    @Nullable
    public String getGodId() {
        if (godId != null && !godId.isEmpty()) {
            return godId;
        }
        BlockState state = getBlockState();
        if (state.hasProperty(SacredAltarBlock.DEITY)) {
            MonumentDeity d = state.getValue(SacredAltarBlock.DEITY);
            if (d != MonumentDeity.NONE && d != MonumentDeity.OTHER) {
                return "runic_gods:" + d.getSerializedName();
            }
        }
        return null;
    }

    public SacredSiteRegistry.SiteKind getSiteKind() {
        return siteKind;
    }

    public String getSiteName() {
        return siteName;
    }

    public boolean isCaretakerSpawned() {
        return caretakerSpawned;
    }

    public void markCaretakerSpawned() {
        if (!caretakerSpawned) {
            caretakerSpawned = true;
            setChanged();
        }
    }

    public void syncDeityProperty() {
        if (level == null || level.isClientSide() || godId == null) return;
        BlockState state = getBlockState();
        if (state.hasProperty(SacredAltarBlock.DEITY)) {
            MonumentDeity deity = MonumentDeity.of(godId);
            if (state.getValue(SacredAltarBlock.DEITY) != deity) {
                level.setBlock(worldPosition, state.setValue(SacredAltarBlock.DEITY, deity), 3);
            }
        }
    }

    public static void serverTick(ServerLevel level, BlockPos pos, BlockState state, SacredAltarBlockEntity altar) {
        if (altar.registeredInWorld && (level.getGameTime() + pos.hashCode()) % 100 != 0) {
            return;
        }
        String resolvedGod = altar.getGodId();
        if (resolvedGod == null || resolvedGod.isEmpty()) {
            return;
        }
        if (!altar.registeredInWorld) {
            SacredSiteRegistry.Record record = SacredSiteService.ensureRegistered(level, pos, altar);
            if (record != null) {
                altar.siteId = record.siteId();
                altar.registeredInWorld = true;
                altar.setChanged();
            }
        }
        if (altar.siteKind == SacredSiteRegistry.SiteKind.TEMPLE && !altar.caretakerSpawned) {
            SacredSiteService.ensureTempleCaretaker(level, pos, altar);
        }
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID("SiteId")) {
            siteId = tag.getUUID("SiteId");
        }
        if (tag.contains("GodId", Tag.TAG_STRING)) {
            String raw = tag.getString("GodId");
            godId = raw.isEmpty() ? null : raw;
        }
        if (tag.contains("SiteKind", Tag.TAG_STRING)) {
            siteKind = SacredSiteRegistry.SiteKind.parse(tag.getString("SiteKind"));
        }
        if (tag.contains("SiteName", Tag.TAG_STRING)) {
            siteName = tag.getString("SiteName");
        }
        caretakerSpawned = tag.getBoolean("CaretakerSpawned");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writePublic(tag);
        tag.putBoolean("CaretakerSpawned", caretakerSpawned);
    }

    private void writePublic(CompoundTag tag) {
        if (siteId != null) {
            tag.putUUID("SiteId", siteId);
        }
        if (godId != null) {
            tag.putString("GodId", godId);
        }
        tag.putString("SiteKind", siteKind.name());
        if (siteName != null && !siteName.isEmpty()) {
            tag.putString("SiteName", siteName);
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
