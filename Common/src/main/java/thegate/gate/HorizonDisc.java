package thegate.gate;

import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.util.Quaternion4f;
import com.github.retrooper.packetevents.util.Vector3f;
import com.packageing.tools.packagetools.entitys.ArmorStand;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import me.tofaa.entitylib.meta.display.ItemDisplayMeta;
import me.tofaa.entitylib.wrapper.WrapperEntity;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Vector;
import thegate.main.GuiSkin;
import thegate.main.TheGateMain;

/**
 * The event horizon as one solid, round surface: a client-side item display showing the
 * "event_horizon" model from the Aetherius resource pack, instead of the glass panes on armor stands.
 * When the pack also has the "event_horizon_kawoosh" model, the gate opens like this instead of with panes:
 * a ring of water forms at the edge and closes in (models "event_horizon_form_1".."_5"), a burst of water
 * surges out and back (the kawoosh), then the horizon settles into its steady look.
 * <p>
 * Only used while the optional Aetherius Core plugin sends players that pack (and the model is in it),
 * and only for Java players - Bedrock players (Geyser) don't get the pack, so they keep the panes.
 */
public final class HorizonDisc {

    /** Height of an armor stand's head above the stand: the gate's rings are drawn around this. */
    private static final double HEAD_HEIGHT = 1.4385;
    /** Full light (block 15, sky 15), so the horizon glows like a portal. */
    private static final int FULL_BRIGHT = (15 << 4) | (15 << 20);
    /** Kawoosh length while it's "in" (0 makes the display vanish on some clients, so keep a sliver). */
    private static final float KAWOOSH_MIN = 0.02f;

    private final WrapperEntity entity;
    /** The steady look, and the 5 forming steps (null when the pack hasn't got them). */
    private final NamespacedKey steady;
    private final NamespacedKey[] forms;
    private NamespacedKey shown;
    /** The kawoosh, or null when the pack hasn't got its model. */
    private final WrapperEntity kawoosh;
    private final float size;
    private final float kawooshLength;
    private final float kawooshWidth;
    private boolean kawooshGone = false;

    private HorizonDisc(WrapperEntity entity, NamespacedKey steady, NamespacedKey[] forms, NamespacedKey shown,
                        WrapperEntity kawoosh, float size, float kawooshLength, float kawooshWidth) {
        this.entity = entity;
        this.steady = steady;
        this.forms = forms;
        this.shown = shown;
        this.kawoosh = kawoosh;
        this.size = size;
        this.kawooshLength = kawooshLength;
        this.kawooshWidth = kawooshWidth;
    }

    /** The disc for this gate, or null when it can't be shown (no Aetherius pack, no model, turned off). */
    public static HorizonDisc create(GateObject gate) {
        FileConfiguration cfg = TheGateMain.theGateMain.getConfig();
        if (!cfg.getBoolean("HorizonSkin.Enabled", true)) return null;
        NamespacedKey key = model(cfg.getString("HorizonSkin.Skin", "event_horizon"));
        if (key == null) return null;
        try {
            double radius = Math.max(0.5, cfg.getDouble("HorizonSkin.Radius", 2.85));
            float facingDeg = gate.getFacing() * 90.0f;
            // the same spot the pane horizon is built around (CreateGate.CreateEventHorizon), at head height
            Vector back = CreateGate.getRotBaseVector(new Vector(0.0, 0.0, -0.25), 0.0, Math.toRadians(facingDeg));
            double x = gate.getGate().getX() + 0.5 + back.getX();
            double y = gate.getGate().getY() + 1.5 + back.getY() + HEAD_HEIGHT + cfg.getDouble("HorizonSkin.OffsetY", 0.0);
            double z = gate.getGate().getZ() + 0.5 + back.getZ();
            float size = (float) (radius * 2.0); // the models are one block wide

            NamespacedKey[] forms = new NamespacedKey[5];
            for (int i = 0; i < 5; i++) {
                forms[i] = model(cfg.getString("HorizonSkin.FormSkin", "event_horizon_form_") + (i + 1));
                if (forms[i] == null) {
                    forms = null; // the pack hasn't got them all: no forming steps
                    break;
                }
            }
            NamespacedKey first = forms != null ? forms[0] : key;
            WrapperEntity disc = display(first);
            ItemDisplayMeta dm = disc.getEntityMeta(ItemDisplayMeta.class);
            dm.setScale(new Vector3f(size, size, size));
            disc.spawn(new Location(x, y, z, facingDeg, 0.0f));

            WrapperEntity burst = null;
            float length = (float) Math.max(0.0, cfg.getDouble("HorizonSkin.KawooshLength", 1.0));
            float width = (float) (size * Math.max(0.05, cfg.getDouble("HorizonSkin.KawooshWidth", 0.5)));
            NamespacedKey burstKey = cfg.getBoolean("HorizonSkin.Kawoosh", true) && length > 0
                    ? model(cfg.getString("HorizonSkin.KawooshSkin", "event_horizon_kawoosh")) : null;
            if (burstKey != null) {
                burst = display(burstKey);
                ItemDisplayMeta km = burst.getEntityMeta(ItemDisplayMeta.class);
                // the model reaches out along its +z; turn it to the gate's front (the way the pane kawoosh
                // goes). The client turns item displays half a turn first, so +z starts out as -z.
                Vector f = gate.getFacingVector();
                double angle = Math.atan2(-f.getX(), -f.getZ());
                km.setLeftRotation(new Quaternion4f(0f, (float) Math.sin(angle / 2), 0f, (float) Math.cos(angle / 2)));
                km.setScale(new Vector3f(width, width, size * KAWOOSH_MIN));
                burst.spawn(new Location(x, y, z, 0.0f, 0.0f));
            }
            return new HorizonDisc(disc, key, forms, first, burst, size, length, width);
        } catch (RuntimeException | LinkageError ex) {
            TheGateMain.theGateMain.getLogger().warning("Couldn't draw the event horizon skin, using the glass panes: " + ex);
            return null;
        }
    }

    private static NamespacedKey model(String skin) {
        String model = GuiSkin.skinModel(skin);
        return model == null ? null : NamespacedKey.fromString(model);
    }

    /** A glowing item display showing this model (not spawned yet). */
    private static WrapperEntity display(NamespacedKey model) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(model);
        item.setItemMeta(meta);
        WrapperEntity e = new WrapperEntity(EntityTypes.ITEM_DISPLAY);
        ItemDisplayMeta dm = e.getEntityMeta(ItemDisplayMeta.class);
        dm.setItem(SpigotConversionUtil.fromBukkitItemStack(item));
        dm.setDisplayType(ItemDisplayMeta.DisplayType.NONE);
        dm.setBrightnessOverride(FULL_BRIGHT);
        dm.setShadowRadius(0f);
        return e;
    }

    /** Changes the model the disc shows (everyone watching sees it at once). */
    private void show(NamespacedKey model) {
        if (model == null || model.equals(this.shown)) return;
        this.shown = model;
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(model);
        item.setItemMeta(meta);
        this.entity.getEntityMeta(ItemDisplayMeta.class).setItem(SpigotConversionUtil.fromBukkitItemStack(item));
        this.entity.refresh();
    }

    /** Forming step 1-5: a ring of water at the edge (1) closing in to a full disc of water (5). */
    public void setForm(int step) {
        if (this.forms != null) this.show(this.forms[Math.max(1, Math.min(5, step)) - 1]);
    }

    /** The open gate's steady look. */
    public void setSteady() {
        this.show(this.steady);
    }

    /** Java players see the disc; Bedrock players keep the panes. */
    public boolean usableFor(Player p) {
        return !ArmorStand.isBedrock(p);
    }

    public void showTo(Player p) {
        this.entity.addViewer(p.getUniqueId());
        this.entity.refresh();
    }

    public void hideFrom(Player p) {
        this.entity.removeViewer(p.getUniqueId());
        if (this.kawoosh != null) this.kawoosh.removeViewer(p.getUniqueId());
    }

    // ---------- the kawoosh ----------

    /** True when this disc opens with the water burst (the pack has its model). */
    public boolean hasKawoosh() {
        return this.kawoosh != null && !this.kawooshGone;
    }

    public void showKawoosh(Player p) {
        if (!this.hasKawoosh()) return;
        this.kawoosh.addViewer(p.getUniqueId());
        this.kawoosh.refresh();
    }

    /**
     * Stretches the burst: 0 = in the horizon, 1 = all the way out. The clients glide to it over this many
     * ticks, so it moves smoothly between the animation steps.
     */
    public void setKawoosh(double out, int ticks) {
        if (!this.hasKawoosh()) return;
        float len = (float) Math.max(KAWOOSH_MIN, out * this.kawooshLength);
        ItemDisplayMeta km = this.kawoosh.getEntityMeta(ItemDisplayMeta.class);
        km.setInterpolationDelay(0);
        km.setTransformationInterpolationDuration(Math.max(1, ticks));
        km.setScale(new Vector3f(this.kawooshWidth, this.kawooshWidth, this.size * len));
        this.kawoosh.refresh();
    }

    /** The burst is over: take it away (the disc stays). */
    public void endKawoosh() {
        if (this.kawoosh != null && !this.kawooshGone) {
            this.kawooshGone = true;
            this.kawoosh.remove();
        }
    }

    /** Takes the disc (and the burst) away from everyone. */
    public void remove() {
        this.endKawoosh();
        this.entity.remove();
    }
}
