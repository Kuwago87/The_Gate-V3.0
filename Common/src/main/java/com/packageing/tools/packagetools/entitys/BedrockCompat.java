package com.packageing.tools.packagetools.entitys;

import org.bukkit.entity.Player;

/**
 * Optional bridge to Geyser's API. The_Gate does NOT require Geyser - servers that don't run it
 * must keep working exactly as before. Every reference to org.geysermc.* is isolated to this one
 * class and guarded, so a missing (or older) Geyser install can never break gate creation for
 * everyone else, it just makes isBedrock() always return false.
 */
final class BedrockCompat {

    // Only ever latches to TRUE once confirmed - Geyser doesn't unload itself mid-session, so that's safe
    // to cache permanently. A FALSE result is never cached: The_Gate now loads BEFORE Geyser-Spigot (see
    // plugin.yml - needed for GeyserSkullSync.java to write its mappings file in time), so the very first
    // check can genuinely run before Geyser's classes exist on the classpath yet. Locking that in
    // permanently (the previous version used `static final`, computed once) would make isBedrock() return
    // false for the rest of the server's uptime even once Geyser finishes loading moments later - exactly
    // the bug that caused the whole gate to stop appearing on Bedrock regardless of restart or reload.
    private static volatile boolean geyserPresent = false;
    /** When a "no Geyser" answer may be checked again (milliseconds). */
    private static volatile long nextCheck = 0L;
    private static final long RECHECK_MS = 5000L;

    private BedrockCompat() {}

    /*
     * 3.3.3: this used to call Class.forName("org.geysermc...") on EVERY call while Geyser wasn't there. On a
     * server without Geyser that never succeeds, and each failed lookup searches every plugin's jar while
     * holding Paper's shared class-loading lock - once per gate part, per player. With the 30-second
     * BedrockEquipmentRefresher re-sending whole gates (and the gate animations doing the same on other
     * threads), that froze the server for 15+ seconds at a time. Now a "no" is cheap: Geyser is looked up
     * by plugin name (a map lookup), at most every 5 seconds, and its class is only loaded - from Geyser's
     * own class loader - once Geyser is actually enabled.
     */
    static boolean isGeyserPresent() {
        if (geyserPresent) {
            return true;
        }
        long now = System.currentTimeMillis();
        if (now < nextCheck) {
            return false;
        }
        nextCheck = now + RECHECK_MS;
        org.bukkit.plugin.Plugin geyser = org.bukkit.Bukkit.getPluginManager().getPlugin("Geyser-Spigot");
        if (geyser == null || !geyser.isEnabled()) {
            return false; // not installed, or not enabled yet (checked again in a few seconds)
        }
        try {
            Class.forName("org.geysermc.geyser.api.GeyserApi", false, geyser.getClass().getClassLoader());
            geyserPresent = true;
        } catch (Throwable t) {
            // an old or unusual Geyser without this API: treated as no Geyser
        }
        return geyserPresent;
    }

    /** True if this player is connected through Geyser (a Bedrock client). Always false if Geyser isn't installed. */
    static boolean isBedrock(Player p) {
        if (!isGeyserPresent()) return false;
        try {
            return org.geysermc.geyser.api.GeyserApi.api().isBedrockPlayer(p.getUniqueId());
        } catch (Throwable t) {
            // GeyserApi.api() can be null very early (before Geyser finishes enabling) - treat that as "not bedrock"
            // rather than letting a NPE bubble up into gate creation.
            return false;
        }
    }
}
