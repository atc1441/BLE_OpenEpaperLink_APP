package de.atc1441.oepllink.core.log;

/** Hands out one logger per class, named after it. */
public final class LoggerFactory {
    private LoggerFactory() {
    }

    public static Logger getLogger(final Class<?> owner) {
        return new Logger(owner.getSimpleName());
    }

    public static Logger getLogger(final String name) {
        return new Logger(name);
    }
}
