package dev.sanctuaryorbs.core;

/** Selected by Gradle, never by game configuration. */
public final class BuildEdition {
    public static final boolean CHEAT =
// #if CHEAT
        true;
// #else
        false;
// #endif
    public static boolean feature(String id) { return CHEAT || !java.util.Set.of("leap","closechest","hollows","leftclicker","rightclicker","experiments").contains(id); }
    public static boolean espDepth(boolean configured) { return !CHEAT || configured; }
    public static final String NAME = CHEAT ? "Cheat" : "Legit";
    private BuildEdition() {}
}
