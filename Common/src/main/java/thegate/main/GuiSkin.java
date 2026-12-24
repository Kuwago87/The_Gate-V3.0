package thegate.main;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Resource pack skin for the DHD dial menu (GuiSkin.DHD in config.yml). The window title becomes a glyph
 * from a custom font that the pack draws as the whole window background (assets/thegate/font/gui.json ->
 * textures/gui/container/the_gate.png). Building that title needs Paper's text components, so the Paper
 * build installs the title part (PaperGuiSkin); on Spigot the menu keeps its normal look.
 */
public final class GuiSkin {

    /** Aetherius Core, also under its old (misspelled) name AethieusCore, or null. */
    private static org.bukkit.plugin.Plugin findAetheriusCore() {
        org.bukkit.plugin.Plugin core = org.bukkit.Bukkit.getPluginManager().getPlugin("AetheriusCore");
        return core != null ? core : org.bukkit.Bukkit.getPluginManager().getPlugin("AethieusCore");
    }

    private GuiSkin() {
    }

    /**
     * True if the DHD skin is turned on in config.yml, this build can draw it, and the Aetherius Core plugin
     * sends players the Aetherius resource pack (without it the menu keeps its normal look).
     */
    public static boolean dhdEnabled() {
        return supported && TheGateMain.theGateMain.getConfig().getBoolean("GuiSkin.DHD.Enabled", true)
                && aetheriusPackActive();
    }

    /** True while the optional Aetherius Core plugin is running and players get its resource pack (looked up by name). */
    public static boolean aetheriusPackActive() {
        org.bukkit.plugin.Plugin core = findAetheriusCore();
        if (core == null || !core.isEnabled()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(core.getClass().getMethod("resourcePackActive").invoke(core));
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return false;
        }
    }

    /**
     * The item model of an Aetherius Core skin (like "event_horizon") as "namespace:path", or null without
     * Aetherius Core, without its resource pack, or when that model isn't in the pack (looked up by name).
     */
    public static String skinModel(String id) {
        org.bukkit.plugin.Plugin core = findAetheriusCore();
        if (core == null || !core.isEnabled()) {
            return null;
        }
        try {
            Object out = core.getClass().getMethod("skinModel", String.class).invoke(core, id);
            return out instanceof String s ? s : null;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
    }

    /** Set by the Paper build once it has installed the skinned title. */
    public static boolean supported = false;

    /**
     * The menu's background glass panes stay (they keep the menu's click handling as it was) but are made
     * invisible with a blank item model from the pack and show no tooltip, so the skin shows through.
     */
    public static void hideFiller(ItemStack item) {
        if (item == null || !isFiller(item.getType())) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        blankModel(meta);
        meta.setHideTooltip(true);
        item.setItemMeta(meta);
    }

    /** Gives an item the pack's invisible model (GuiSkin.DHD.FillerModel). */
    static void blankModel(ItemMeta meta) {
        String model = TheGateMain.theGateMain.getConfig().getString("GuiSkin.DHD.FillerModel", "thegate:blank");
        NamespacedKey key = model == null || model.isBlank() ? null : NamespacedKey.fromString(model);
        if (key != null) {
            meta.setItemModel(key);
        }
    }

    private static boolean isFiller(Material m) {
        return m == Material.BLACK_STAINED_GLASS_PANE || m == Material.RED_STAINED_GLASS_PANE
                || m == Material.WHITE_STAINED_GLASS_PANE;
    }
}
