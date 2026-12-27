package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.capability.PlayerDivinityData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;

/**
 * Persistent entity data attachments (NeoForge 1.21.1 successor to player capabilities).
 * Cloning on death and End-portal return is owned explicitly by {@code CapabilityHandler.onPlayerClone}.
 */
public final class ModAttachments {

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, RunicGodsMod.MODID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<PlayerDivinityData>> DIVINITY =
            ATTACHMENTS.register("divinity", () -> AttachmentType.builder(PlayerDivinityData::new)
                    .serialize(new IAttachmentSerializer<CompoundTag, PlayerDivinityData>() {
                        @Override
                        public PlayerDivinityData read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
                            PlayerDivinityData data = new PlayerDivinityData();
                            data.load(tag);
                            return data;
                        }

                        @Override
                        public @Nullable CompoundTag write(PlayerDivinityData attachment, HolderLookup.Provider provider) {
                            return attachment.save();
                        }
                    })
                    .build());

    private ModAttachments() {
    }
}
