package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.boss.GodBossEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, RunicGodsMod.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<GodBossEntity>> GOD_BOSS = ENTITIES.register("god_boss",
            () -> EntityType.Builder.<GodBossEntity>of(GodBossEntity::new, MobCategory.MONSTER)
                    .sized(0.9F, 2.925F)
                    .clientTrackingRange(64)
                    .fireImmune()
                    .build("god_boss"));

    public static final DeferredHolder<EntityType<?>, EntityType<com.otectus.runic_gods.entity.DivineAcolyteEntity>> DIVINE_ACOLYTE = ENTITIES.register("acolyte",
            () -> EntityType.Builder.<com.otectus.runic_gods.entity.DivineAcolyteEntity>of(
                            com.otectus.runic_gods.entity.DivineAcolyteEntity::new, MobCategory.CREATURE)
                    .sized(0.6F, 1.95F)
                    .clientTrackingRange(48)
                    .build("acolyte"));
}
