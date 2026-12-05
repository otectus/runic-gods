package com.otectus.runic_gods.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads Forge's {@code persistentData} field without lazily allocating a CompoundTag. */
@Mixin(Entity.class)
public interface EntityPersistentDataAccessor {
    @Accessor(value = "persistentData", remap = false)
    @Nullable CompoundTag runic_gods$rawPersistentData();
}
