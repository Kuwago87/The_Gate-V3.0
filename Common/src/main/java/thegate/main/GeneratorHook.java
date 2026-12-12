package thegate.main;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import thegate.animaitons.IrisAnimation;
import thegate.gate.GateManager;
import thegate.gate.GateObject;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Optional link to the RedstoneGenerator plugin (soft dependency, looked up by reflection so The Gate builds
 * and runs without it). While it's installed and RedstoneGenerator.Enabled is true in config.yml:
 * <ul>
 *   <li>the DIALING gate needs a running generator whose zone covers it, and dialing costs energy that
 *       grows with the distance (another world / another server cost a flat amount);</li>
 *   <li>an open wormhole adds a load to that generator every second, and closes if the generator stops;</li>
 *   <li>a gate's DHD block can be linked to a generator as a contraption: its switch opens/closes the iris
 *       (switch ON = iris closed), and using the iris from the DHD menu moves the switch to match.</li>
 * </ul>
 * The gate being dialed needs no power.
 */
public final class GeneratorHook {

    public static final String PLUGIN_NAME = "RedstoneGenerator";
    private static final long DRIVE_FRESH_MS = 2500L;

    private static Plugin generatorPlugin;
    private static Method powersArea;
    private static Method availableEnergy;
    private static Method drawEnergy;
    private static Method setExternalState;
    private static boolean warned;
    /** DHD blocks RedstoneGenerator is currently driving (last time it told us the switch state). */
    private static final Map<Location, Long> driven = new HashMap<Location, Long>();

    private GeneratorHook() {
    }

    // ---------------------------------------------------------------- config

    private static Plugin gate() {
        return TheGateMain.theGateMain;
    }

    private static boolean enabledInConfig() {
        return gate().getConfig().getBoolean("RedstoneGenerator.Enabled", true);
    }

    private static String msg(String key, String def, String... replace) {
        String out = gate().getConfig().getString("RedstoneGenerator.Messages." + key, def);
        if (out == null) {
            out = def;
        }
        out = out.replace("&", "§");
        for (int i = 0; i + 1 < replace.length; i += 2) {
            out = out.replace(replace[i], replace[i + 1]);
        }
        return out;
    }

    // ---------------------------------------------------------------- connection

    /** True while dialing needs generator power (RedstoneGenerator installed, enabled, and new enough). */
    public static boolean isActive() {
        if (gate() == null || !enabledInConfig()) {
            return false;
        }
        Plugin found = Bukkit.getPluginManager().getPlugin(PLUGIN_NAME);
        if (found == null || !found.isEnabled()) {
            return false;
        }
        if (found != generatorPlugin) {
            connect(found);
        }
        return powersArea != null;
    }

    private static void connect(Plugin found) {
        generatorPlugin = found;
        powersArea = null;
        availableEnergy = null;
        drawEnergy = null;
        setExternalState = null;
        Class<?> c = found.getClass();
        try {
            powersArea = c.getMethod("powersArea", World.class,
                    int.class, int.class, int.class, int.class, int.class, int.class);
        } catch (NoSuchMethodException ex) {
            if (!warned) {
                warned = true;
                gate().getLogger().warning(PLUGIN_NAME + " is installed but too old to power gates - update it.");
            }
            return;
        }
        try {
            availableEnergy = c.getMethod("availableEnergy", World.class,
                    int.class, int.class, int.class, int.class, int.class, int.class, Predicate.class);
            drawEnergy = c.getMethod("drawEnergy", World.class,
                    int.class, int.class, int.class, int.class, int.class, int.class, int.class, Predicate.class);
        } catch (NoSuchMethodException ex) {
            gate().getLogger().warning(PLUGIN_NAME + " is too old to charge energy for dialing - gates only need power.");
        }
        try {
            setExternalState = c.getMethod("setExternalState", Block.class, boolean.class);
        } catch (NoSuchMethodException ignored) {
            // older RedstoneGenerator: the iris switch can't be moved from the DHD menu
        }
        try {
            Predicate<Block> isTarget = GeneratorHook::isDhd;
            BiPredicate<Player, Block> mayLink = GeneratorHook::mayLink;
            BiConsumer<Block, Boolean> apply = GeneratorHook::applyIris;
            try {
                // "starts off": a linked DHD without a lever/button keeps the iris open until it's closed by
                // hand (DHD menu), and the generator remembers that over restarts. Without this, a running
                // generator would close the iris on its own - and a closed iris kills whoever walks through.
                c.getMethod("registerExternalTarget", String.class, Predicate.class, BiPredicate.class,
                                BiConsumer.class, boolean.class)
                        .invoke(found, "Gate DHD (iris)", isTarget, mayLink, apply, true);
            } catch (NoSuchMethodException older) {
                // older RedstoneGenerator: a running generator closes the iris of a DHD linked without a switch
                c.getMethod("registerExternalTarget", String.class, Predicate.class, BiPredicate.class, BiConsumer.class)
                        .invoke(found, "Gate DHD (iris)", isTarget, mayLink, apply);
            }
        } catch (NoSuchMethodException ignored) {
            // older RedstoneGenerator: no iris switches
        } catch (ReflectiveOperationException | RuntimeException ex) {
            gate().getLogger().log(Level.WARNING, "Could not register gate DHDs as " + PLUGIN_NAME + " contraptions.", ex);
        }
        try {
            c.getMethod("registerLoadSource", String.class, Supplier.class)
                    .invoke(found, "The Gate", (Supplier<List<Map<String, Object>>>) GeneratorHook::wormholeLoads);
        } catch (NoSuchMethodException ignored) {
            // older RedstoneGenerator: open wormholes add no load
        } catch (ReflectiveOperationException | RuntimeException ex) {
            gate().getLogger().log(Level.WARNING, "Could not report wormhole power draw to " + PLUGIN_NAME + ".", ex);
        }
        gate().getLogger().info("Hooked into " + PLUGIN_NAME + " - dialing gates now need a running generator.");
    }

    // ---------------------------------------------------------------- power + dialing cost

    private static World worldOf(GateObject g) {
        return g.getGate() == null ? null : Bukkit.getWorld(g.getWorldName());
    }

    /** True if a running generator covers this gate (always true while the hook is inactive). */
    public static boolean isPowered(GateObject g) {
        if (!isActive()) {
            return true;
        }
        World w = worldOf(g);
        if (w == null) {
            return true;
        }
        Location l = g.getGate();
        try {
            return (Boolean) powersArea.invoke(generatorPlugin, w, l.getBlockX(), l.getBlockY(), l.getBlockZ(),
                    l.getBlockX(), l.getBlockY(), l.getBlockZ());
        } catch (ReflectiveOperationException | RuntimeException ex) {
            gate().getLogger().log(Level.WARNING, "Could not ask " + PLUGIN_NAME + " for power - treating the gate as powered.", ex);
            return true;
        }
    }

    /** Energy to dial from "from" to "to" (to == null: a gate on another server). */
    public static int dialCost(GateObject from, GateObject to) {
        if (to == null) {
            return gate().getConfig().getInt("RedstoneGenerator.DialCost.OtherServer", 300);
        }
        if (!from.getWorldName().equals(to.getWorldName())) {
            return gate().getConfig().getInt("RedstoneGenerator.DialCost.OtherWorld", 150);
        }
        int base = gate().getConfig().getInt("RedstoneGenerator.DialCost.Base", 20);
        int perEnergy = Math.max(1, gate().getConfig().getInt("RedstoneGenerator.DialCost.BlocksPerEnergy", 50));
        Location a = from.getGate();
        Location b = to.getGate();
        // by coordinates - stored gate locations may not carry a World object
        double distance = Math.sqrt(Math.pow(a.getX() - b.getX(), 2) + Math.pow(a.getY() - b.getY(), 2)
                + Math.pow(a.getZ() - b.getZ(), 2));
        return base + (int) Math.ceil(distance / perEnergy);
    }

    private static Predicate<Block> dhdOf(GateObject g) {
        Location dhd = g.hasDHD() ? g.getDHD() : null;
        return b -> dhd != null && b.getX() == dhd.getBlockX() && b.getY() == dhd.getBlockY()
                && b.getZ() == dhd.getBlockZ() && b.getWorld().getName().equals(g.getWorldName());
    }

    /**
     * Call right before a dial starts: checks the dialing gate has power and pays the energy cost. Tells
     * the player why and returns false if it can't. Always true while the hook is inactive.
     */
    public static boolean payForDial(GateObject from, GateObject to, Player player) {
        if (!isActive()) {
            return true;
        }
        World w = worldOf(from);
        if (w == null) {
            return true;
        }
        if (!isPowered(from)) {
            if (player != null) {
                player.sendMessage(msg("NoPower", "&cThis gate has no power - a running Redstone Generator must cover it."));
            }
            return false;
        }
        if (availableEnergy == null || drawEnergy == null) {
            return true;
        }
        int cost = dialCost(from, to);
        Location l = from.getGate();
        int x = l.getBlockX();
        int y = l.getBlockY();
        int z = l.getBlockZ();
        try {
            int have = (Integer) availableEnergy.invoke(generatorPlugin, w, x, y, z, x, y, z, dhdOf(from));
            if (have < cost || !(Boolean) drawEnergy.invoke(generatorPlugin, w, x, y, z, x, y, z, cost, dhdOf(from))) {
                if (player != null) {
                    player.sendMessage(msg("NotEnoughEnergy", "&cNot enough energy to dial: it needs {NEED}, the generator has {HAVE}.",
                            "{NEED}", String.valueOf(cost), "{HAVE}", String.valueOf(Math.max(0, have))));
                }
                return false;
            }
        } catch (ReflectiveOperationException | RuntimeException ex) {
            gate().getLogger().log(Level.WARNING, "Could not charge dialing energy from " + PLUGIN_NAME + " - dialing for free.", ex);
            return true;
        }
        if (player != null) {
            String text = msg("DialCost", "&7Dialing used &d{COST} &7energy.", "{COST}", String.valueOf(cost));
            if (!text.isEmpty()) {
                player.sendMessage(text);
            }
        }
        return true;
    }

    /** The dialing side of a connection (or a dial in progress). */
    private static boolean isOpenOutgoing(GateObject g) {
        return g.isDialingout() && (g.isActive() || g.isDialinginProssed() || g.woosh != null);
    }

    /** Load source for RedstoneGenerator: every open outgoing wormhole draws RedstoneGenerator.WormholeLoad per second. */
    private static List<Map<String, Object>> wormholeLoads() {
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        double load = gate().getConfig().getDouble("RedstoneGenerator.WormholeLoad", 2.0);
        if (load <= 0) {
            return out;
        }
        for (GateObject g : GateManager.getGatesAsSet()) {
            if (!isOpenOutgoing(g)) {
                continue;
            }
            World w = worldOf(g);
            if (w == null) {
                continue;
            }
            Location l = g.getGate();
            Map<String, Object> m = new HashMap<String, Object>();
            m.put("world", w);
            m.put("minX", l.getBlockX());
            m.put("minY", l.getBlockY());
            m.put("minZ", l.getBlockZ());
            m.put("maxX", l.getBlockX());
            m.put("maxY", l.getBlockY());
            m.put("maxZ", l.getBlockZ());
            m.put("load", load);
            m.put("linkMatch", dhdOf(g));
            out.add(m);
        }
        return out;
    }

    /** Once a second: an outgoing wormhole whose gate lost power closes (both ends). */
    public static final class PowerTask extends BukkitRunnable {
        @Override
        public void run() {
            if (!isActive()) {
                return;
            }
            for (GateObject g : new ArrayList<GateObject>(GateManager.getGatesAsSet())) {
                if (!isOpenOutgoing(g)) {
                    continue;
                }
                World w = worldOf(g);
                Location l = g.getGate();
                if (w == null || !w.isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4) || isPowered(g)) {
                    continue;
                }
                Player who = g.getLastActivatedBy();
                GateObject other = GateManager.getGateWithAddress(g.getDiled());
                g.Deactivate();
                if (other != null && other != g) {
                    other.Deactivate();
                }
                if (who != null && who.isOnline()) {
                    who.sendMessage(msg("PowerLost", "&cGate {ADDRESS} lost power - the wormhole closed.",
                            "{ADDRESS}", g.getAddress()));
                }
            }
            long now = System.currentTimeMillis();
            driven.values().removeIf(t -> now - t > DRIVE_FRESH_MS * 4);
        }
    }

    // ---------------------------------------------------------------- DHD as an iris contraption

    private static GateObject gateOfDhd(Block b) {
        if (Globals.DefaultDHDMaterial == null || b.getType() != Globals.DefaultDHDMaterial) {
            return null;
        }
        java.util.Set<GateObject> gates = GateManager.getGatesInWorld(b.getWorld().getName());
        if (gates == null) {
            return null;
        }
        for (GateObject g : gates) {
            Location d = g.hasDHD() ? g.getDHD() : null;
            if (d != null && d.getBlockX() == b.getX() && d.getBlockY() == b.getY() && d.getBlockZ() == b.getZ()) {
                return g;
            }
        }
        return null;
    }

    private static boolean isDhd(Block b) {
        return gateOfDhd(b) != null;
    }

    private static boolean mayLink(Player p, Block b) {
        GateObject g = gateOfDhd(b);
        return g != null && (g.hasOwningRelation(p) || p.hasPermission(Perms.thegate_admin_editgate.value()));
    }

    /**
     * Called by RedstoneGenerator once a second for a linked DHD: switch ON = iris closed. Without a lever or
     * button, the iris stays open until it's closed from the DHD menu (registered as "starts off").
     */
    private static void applyIris(Block b, Boolean on) {
        GateObject g = gateOfDhd(b);
        if (g == null) {
            return;
        }
        driven.put(b.getLocation(), System.currentTimeMillis());
        setIris(g, on);
    }

    /** Starts the iris animation towards closed/open, like the DHD menu's iris button. */
    private static void setIris(GateObject g, boolean closed) {
        if (g.isIrisClosed() == closed || g.irisAnimaiton != null) {
            return;
        }
        g.setIrisAnimaiton(new IrisAnimation(g, g.isIrisClosed()));
        if (!Globals.DoIrisAnimaiton) {
            g.setIrisAnimaiton(null);
        }
    }

    private static Block dhdBlock(GateObject g) {
        World w = worldOf(g);
        if (!g.hasDHD() || w == null) {
            return null;
        }
        Location d = g.getDHD();
        return w.getBlockAt(d.getBlockX(), d.getBlockY(), d.getBlockZ());
    }

    /** True if this gate's DHD is wired to a Redstone Generator switch right now. */
    public static boolean isIrisSwitched(GateObject g) {
        Block dhd = dhdBlock(g);
        if (dhd == null) {
            return false;
        }
        Long at = driven.get(dhd.getLocation());
        return at != null && System.currentTimeMillis() - at <= DRIVE_FRESH_MS && isActive();
    }

    /**
     * The iris of a switch-wired gate was used by hand (DHD menu, IDC code): asks RedstoneGenerator to move
     * the switch, which then moves the iris. False if that isn't possible (the caller decides what to do).
     */
    public static boolean requestIris(GateObject g, boolean closed) {
        if (!isIrisSwitched(g) || setExternalState == null) {
            return false;
        }
        try {
            return (Boolean) setExternalState.invoke(generatorPlugin, dhdBlock(g), closed);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            gate().getLogger().log(Level.WARNING, "Could not ask " + PLUGIN_NAME + " to move an iris switch.", ex);
            return false;
        }
    }

    public static String irisRefusedMessage() {
        return msg("IrisRefused", "&cThe iris switch can't be moved right now (generator off, or a plate is held down).");
    }
}
