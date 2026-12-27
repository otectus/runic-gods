package com.otectus.runic_gods.content;

import com.otectus.runic_gods.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Stores optional deity and lore key overrides for an Inscribed Stele (NeoForge 1.21.1). */
public class InscribedSteleBlockEntity extends BlockEntity {

    @Nullable
    private String godId;
    private String loreVariant = "shrine";

    public InscribedSteleBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.INSCRIBED_STELE.get(), pos, state);
    }

    @Nullable
    public String getGodId() {
        if (godId != null && !godId.isEmpty()) return godId;
        BlockState state = getBlockState();
        if (state.hasProperty(InscribedSteleBlock.DEITY)) {
            MonumentDeity d = state.getValue(InscribedSteleBlock.DEITY);
            if (d != MonumentDeity.NONE && d != MonumentDeity.OTHER) {
                return "runic_gods:" + d.getSerializedName();
            }
        }
        return null;
    }

    public String getLoreVariant() {
        return loreVariant == null || loreVariant.isEmpty() ? "shrine" : loreVariant;
    }

    public void configure(String godId, String loreVariant) {
        this.godId = godId;
        this.loreVariant = loreVariant == null ? "shrine" : loreVariant;
        setChanged();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("GodId", Tag.TAG_STRING)) {
            String raw = tag.getString("GodId");
            godId = raw.isEmpty() ? null : raw;
        }
        if (tag.contains("LoreVariant", Tag.TAG_STRING)) {
            loreVariant = tag.getString("LoreVariant");
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (godId != null) tag.putString("GodId", godId);
        if (loreVariant != null) tag.putString("LoreVariant", loreVariant);
    }
}
