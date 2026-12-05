package com.otectus.runic_gods.util;

import com.otectus.runic_gods.mixin.EntityPersistentDataAccessor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Non-allocating read helpers over Forge's {@code Entity.persistentData}.
 *
 * Calling {@link Entity#getPersistentData()} on a hot listener creates and retains an empty
 * {@link CompoundTag} on every untouched entity in the world. Reading through the mixin accessor
 * inspects the backing field first and returns {@code null} / defaults without allocating.
 */
public final class PersistentData {

    private PersistentData() {
    }

    /** Returns the entity's raw persistent data tag without allocating one, or {@code null} if absent. */
    @Nullable
    public static CompoundTag peek(@Nullable Entity entity) {
        if (entity == null) {
            return null;
        }
        if (entity instanceof EntityPersistentDataAccessor accessor) {
            return peekRaw(accessor);
        }
        return entity.getPersistentData();
    }

    @Nullable
    static CompoundTag peekRaw(@Nullable EntityPersistentDataAccessor accessor) {
        return accessor == null ? null : accessor.runic_gods$rawPersistentData();
    }

    public static boolean contains(@Nullable Entity entity, String key) {
        return contains(peek(entity), key);
    }

    static boolean contains(@Nullable CompoundTag tag, String key) {
        return tag != null && tag.contains(key);
    }

    public static boolean contains(@Nullable Entity entity, String key, int nbtType) {
        CompoundTag tag = peek(entity);
        return tag != null && tag.contains(key, nbtType);
    }

    public static boolean hasUUID(@Nullable Entity entity, String key) {
        return hasUUID(peek(entity), key);
    }

    static boolean hasUUID(@Nullable CompoundTag tag, String key) {
        return tag != null && tag.hasUUID(key);
    }

    @Nullable
    public static UUID getUUID(@Nullable Entity entity, String key) {
        return getUUID(peek(entity), key);
    }

    @Nullable
    static UUID getUUID(@Nullable CompoundTag tag, String key) {
        return tag != null && tag.hasUUID(key) ? tag.getUUID(key) : null;
    }

    public static long getLong(@Nullable Entity entity, String key) {
        return getLong(peek(entity), key);
    }

    static long getLong(@Nullable CompoundTag tag, String key) {
        return tag != null ? tag.getLong(key) : 0L;
    }

    public static int getInt(@Nullable Entity entity, String key) {
        return getInt(peek(entity), key);
    }

    static int getInt(@Nullable CompoundTag tag, String key) {
        return tag != null ? tag.getInt(key) : 0;
    }

    public static float getFloat(@Nullable Entity entity, String key) {
        return getFloat(peek(entity), key);
    }

    static float getFloat(@Nullable CompoundTag tag, String key) {
        return tag != null ? tag.getFloat(key) : 0f;
    }

    @Nullable
    public static CompoundTag peekCompound(@Nullable Entity entity, String key) {
        return peekCompound(peek(entity), key);
    }

    @Nullable
    static CompoundTag peekCompound(@Nullable CompoundTag tag, String key) {
        if (tag == null || !tag.contains(key, net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            return null;
        }
        return tag.getCompound(key);
    }
}
