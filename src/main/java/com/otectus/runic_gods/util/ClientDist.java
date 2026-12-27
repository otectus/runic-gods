package com.otectus.runic_gods.util;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.Callable;
import java.util.function.Supplier;

/**
 * Physical-side guard replacing Forge's {@code DistExecutor.unsafeRunWhenOn / unsafeCallWhenOn}.
 * Keeps client class references behind unexecuted suppliers on dedicated servers.
 */
public final class ClientDist {

    public static void run(Supplier<Runnable> task) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            task.get().run();
        }
    }

    @Nullable
    public static <T> T call(Supplier<Callable<T>> task) {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            return null;
        }
        try {
            return task.get().call();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private ClientDist() {
    }
}
