package com.otectus.runic_gods.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.otectus.runic_gods.RunicGodsMod;
import com.otectus.runic_gods.network.ModNetwork;
import com.otectus.runic_gods.network.StatusRequestPacket;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The optional status key (unbound by default, so it never collides with
 * another mod's key) and the once-a-second client checks for the first-use
 * tutorials.
 */
@OnlyIn(Dist.CLIENT)
public final class ClientKeys {

    public static final KeyMapping STATUS = new KeyMapping("key.runic_gods.status", KeyConflictContext.IN_GAME,
            InputConstants.UNKNOWN, "key.categories.runic_gods");

    private ClientKeys() {
    }

    @Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        private Registration() {
        }

        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(STATUS);
        }
    }

    @Mod.EventBusSubscriber(modid = RunicGodsMod.MODID, value = Dist.CLIENT)
    public static final class Ticks {
        private Ticks() {
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            while (STATUS.consumeClick()) {
                ModNetwork.sendToServer(new StatusRequestPacket(true));
            }
            if (mc.player.tickCount % 20 == 0) {
                if (mc.player.getInventory().hasAnyMatching(stack -> stack.is(com.otectus.runic_gods.registry.ModItems.RUNE.get()))) {
                    TutorialToasts.show(TutorialToasts.Tip.FIRST_RUNE);
                }
            }
        }
    }
}
