package dev.sanctuaryorbs.core;

/** Coordinate output choices, shared by a module or explicitly overridden by a child. */
public final class DiscoveryConfig {
    public boolean sendCoordinates = false, localCoordinates = false;
    public Channel channel = Channel.PARTY;

    public enum Channel {
        ALL("ac"),
        PARTY("pc"),
        GUILD("gc"),
        COOP("cc");
        public final String command;

        Channel(String command) {
            this.command = command;
        }

        public String key() {
            return "discovery.channel." + name().toLowerCase(java.util.Locale.ROOT);
        }

        public Channel next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public void normalize() {
        if (channel == null) channel = Channel.PARTY;
    }
}
