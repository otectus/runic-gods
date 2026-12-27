package com.otectus.runic_gods.registry;

import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.content.MonumentBlockEntity;
import com.otectus.runic_gods.content.RuinedIdolBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, RunicGodsMod.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MonumentBlockEntity>> MONUMENT =
            BLOCK_ENTITIES.register("monument",
                    () -> BlockEntityType.Builder.of(MonumentBlockEntity::new, ModBlocks.MONUMENT.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RuinedIdolBlockEntity>> RUINED_IDOL =
            BLOCK_ENTITIES.register("ruined_idol",
                    () -> BlockEntityType.Builder.of(RuinedIdolBlockEntity::new, ModBlocks.RUINED_IDOL.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.otectus.runic_gods.content.SacredAltarBlockEntity>> SACRED_ALTAR =
            BLOCK_ENTITIES.register("sacred_altar",
                    () -> BlockEntityType.Builder.of(com.otectus.runic_gods.content.SacredAltarBlockEntity::new, ModBlocks.SACRED_ALTAR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<com.otectus.runic_gods.content.InscribedSteleBlockEntity>> INSCRIBED_STELE =
            BLOCK_ENTITIES.register("inscribed_stele",
                    () -> BlockEntityType.Builder.of(com.otectus.runic_gods.content.InscribedSteleBlockEntity::new, ModBlocks.INSCRIBED_STELE.get()).build(null));

    private ModBlockEntities() {
    }
}
