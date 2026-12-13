package ict.minesunshineone.worldliquor.effect;

import java.util.UUID;

/** Lifecycle handle for the reverse-gravity native hook. */
public interface ReverseGravityHandle extends AutoCloseable {
    void active(UUID id, boolean value);

    void disableAll();

    boolean ready();

    @Override
    void close();
}
