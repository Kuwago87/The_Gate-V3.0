package thegate.main;

import com.gui.tools.guitools.GUIBase;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/**
 * PAPER ONLY: draws the DHD menu with the resource pack skin - the title is the skin glyph (custom font)
 * followed by the menu's normal name on top. See GuiSkin for the config and the invisible filler panes.
 */
public final class PaperGuiSkin implements GUIBase.InventoryCreator {

    public static void install() {
        GUIBase.inventoryCreator = new PaperGuiSkin();
        GuiSkin.supported = true;
    }

    @Override
    public Inventory create(InventoryHolder holder, int size, String title, String tag) {
        if (!"DHD_GUI".equals(tag) || !GuiSkin.dhdEnabled()) {
            return null; // normal menu
        }
        FileConfiguration c = TheGateMain.theGateMain.getConfig();
        Key font = Key.key(c.getString("GuiSkin.DHD.Font", "thegate:gui"));
        String shift = c.getString("GuiSkin.DHD.Shift", "\uF808");
        String glyph = c.getString("GuiSkin.DHD.Glyph", "\uE000");
        // The client packs font glyphs into 256x256 pages, so big (4x) art is cut into a grid of tiles:
        // glyph, glyph+1, ... row by row, each TileWidth pixels wide, stacked by the font's row ascents.
        int cols = Math.max(1, c.getInt("GuiSkin.DHD.Columns", 1));
        int rows = Math.max(1, c.getInt("GuiSkin.DHD.Rows", 1));
        int tileWidth = Math.max(1, c.getInt("GuiSkin.DHD.TileWidth", 44));
        char first = glyph == null || glyph.isEmpty() ? '\uE000' : glyph.charAt(0);
        StringBuilder tiles = new StringBuilder(shift);
        for (int r = 0; r < rows; r++) {
            for (int col = 0; col < cols; col++) {
                tiles.append((char) (first + r * cols + col));
                boolean last = r == rows - 1 && col == cols - 1;
                if (!last) {
                    tiles.append(shiftBack(1)); // a glyph advances its width + 1
                }
            }
            if (r < rows - 1) {
                tiles.append(shiftBack(cols * tileWidth)); // back to the left edge for the next row
            }
        }
        // white so the texture isn't tinted; the shift moves the art to the window's left edge
        Component skin = Component.text(tiles.toString(), NamedTextColor.WHITE).font(font);
        Component out = Component.empty().decoration(TextDecoration.ITALIC, false).append(skin);
        if (c.getBoolean("GuiSkin.DHD.ShowName", true)) {
            // after the glyph the cursor sits at the art's right edge: step back to where a normal title starts
            int back = Math.max(0, c.getInt("GuiSkin.DHD.NameShift", 169));
            TextColor color = TextColor.fromHexString(c.getString("GuiSkin.DHD.NameColor", "#ffffff"));
            // the lang.yml colours (&5 / &3) are too dark on the skin: plain text in NameColor
            String plain = PlainTextComponentSerializer.plainText().serialize(
                    LegacyComponentSerializer.legacySection().deserialize(title == null ? "" : title));
            Component name = Component.text(plain, color != null ? color : NamedTextColor.WHITE)
                    .font(Key.key("minecraft:default"));
            out = out.append(Component.text(shiftBack(back), NamedTextColor.WHITE).font(font)).append(name);
        }
        return Bukkit.createInventory(holder, size, out);
    }

    /** Characters from the pack's space font that move the cursor back this many pixels (\uF801 = -1 ... \uF880 = -128). */
    private static String shiftBack(int pixels) {
        StringBuilder sb = new StringBuilder();
        int left = pixels;
        for (int step : new int[]{128, 64, 32, 16, 8, 4, 2, 1}) {
            while (left >= step) {
                sb.append((char) ('\uF800' + step));
                left -= step;
            }
        }
        return sb.toString();
    }
}
