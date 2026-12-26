package dev.sanctuaryorbs.core;

import net.hypixel.modapi.HypixelModAPI;
import net.hypixel.modapi.packet.impl.clientbound.event.ClientboundLocationPacket;
import net.minecraft.client.Minecraft;
import dev.sanctuaryorbs.adventure.AdventureFeatures;

/** Authoritative location events only. No chat commands, account service, IRC or lobby guesses. */
public final class AdventureLocation {
    private static String mode = "", server = "";
    private static boolean skyblock;
    private static long generation;

    public static void init() {
        var api = HypixelModAPI.getInstance();
        api.createHandler(
                ClientboundLocationPacket.class,
                packet -> {
                    var connection = Minecraft.getInstance().getConnection();
                    Minecraft.getInstance()
                            .execute(() -> {
                                if (connection == null
                                        || connection != Minecraft.getInstance().getConnection())
                                    return;
                                update(
                                        packet.getServerType().map(t -> t.getName()).orElse(""),
                                        packet.getMode().orElse(""),
                                        packet.getServerName());
                            });
                });
        api.subscribeToEventPacket(ClientboundLocationPacket.class);
    }

    static void update(String game, String nextMode, String nextServer) {
        boolean sb = "SkyBlock".equalsIgnoreCase(game);
        if (!mode.equals(nextMode) || !server.equals(nextServer) || skyblock != sb) {
            generation++;
            AdventureFeatures.cancel();
        }
        skyblock = sb;
        mode = nextMode;
        server = nextServer;
    }

    public static void clear() {
        mode = server = "";
        skyblock = false;
        generation++;
    }

    public static String mode() {
        return mode;
    }

    public static String server() {
        return server;
    }

    public static long generation() {
        return generation;
    }

    public static boolean skyblock() {
        return skyblock;
    }

    public static boolean is(String wanted) {
        return skyblock && mode.equals(wanted);
    }

    public static boolean water() {
        return is("lotus_atoll") || is("fishing_1");
    }

    public static boolean lava() {
        return is("crimson_isle");
    }
}
