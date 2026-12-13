package ict.minesunshineone.worldliquor.effect;

import java.util.UUID;
import java.util.function.BiFunction;

public final class NativeReverseGravity implements AutoCloseable {
    private final ReverseGravityHandle handle;

    NativeReverseGravity(ClassLoader pluginLoader, BiFunction<Object, Object, Object> handler) {
        this.handle = WorldLiquorEffectBridge.INSTANCE.installReverseGravity(pluginLoader, handler);
    }

    void active(UUID id, boolean value) {
        this.handle.active(id, value);
    }

    void disableAll() {
        this.handle.disableAll();
    }

    boolean ready() {
        return this.handle.ready();
    }

    @Override
    public void close() {
        this.handle.close();
    }
}
