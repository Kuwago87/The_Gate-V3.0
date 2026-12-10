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

    private GuiSkin() {
    }

    /**
     * True if the DHD skin is turned on in config.yml, this build can draw it, and the Aethieus Core plugin
     * sends players the Aethieus resource pack (without it the menu keeps its normal look).
     */
    public static boolean dhdEnabled() {
        return supported && TheGateMain.theGateMain.getConfig().getBoolean("GuiSkin.DHD.Enabled", true)
                && aethieusPackActive();
    }

    /** True while the optional Aethieus Core plugin is running and players get its resource pack (looked up by name). */
    public static boolean aethieusPackActive() {
        org.bukkit.plugin.Plugin core = org.bukkit.Bukkit.getPluginManager().getPlugin("AethieusCore");
        if (core == null || !core.isEnabled()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(core.getClass().getMethod("resourcePackActive").invoke(core));
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return false;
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
        String model = TheGateMain.theGateMain.getConfig().getString("GuiSkin.DHD.FillerModel", "thegate:blank");
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        NamespacedKey key = model == null || model.isBlank() ? null : NamespacedKey.fromString(model);
        if (key != null) {
            meta.setItemModel(key);
        }
        meta.setHideTooltip(true);
        item.setItemMeta(meta);
    }

    private static boolean isFiller(Material m) {
        return m == Material.BLACK_STAINED_GLASS_PANE || m == Material.RED_STAINED_GLASS_PANE
                || m == Material.WHITE_STAINED_GLASS_PANE;
    }
}
