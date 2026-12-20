package dev.phantom.client.modules.render;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.render.Projection;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ListSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Chat;
import dev.phantom.client.waypoints.WaypointManager;
import dev.phantom.client.gui.LabelText;
import dev.phantom.client.gui.QuadBatch;
import dev.phantom.client.util.Lang;

/**
 * Findet die nächsten Strukturen (Dorf, Festung, Antike Stadt usw.). Nur im Einzelspieler, weil der Server den Seed nicht
 * an den Client schickt.
 */
public class StructureFinder extends Module {
	private enum Dim {
		OVERWORLD("in der Oberwelt"), NETHER("im Nether"), END("im End");

		final String text;

		Dim(String text) {
			this.text = text;
		}
	}

	private enum Type {
		VILLAGE("Dorf", 0x8BC34A, Dim.OVERWORLD, "village_plains", "village_desert", "village_savanna",
			"village_snowy", "village_taiga"),
		STRONGHOLD("Festung", 0x66BB6A, Dim.OVERWORLD, "stronghold"),
		ANCIENT_CITY("Antike Stadt", 0x26C6DA, Dim.OVERWORLD, "ancient_city"),
		TRIAL_CHAMBERS("Prüfungskammer", 0xFF9100, Dim.OVERWORLD, "trial_chambers"),
		MANSION("Waldanwesen", 0x8D6E63, Dim.OVERWORLD, "mansion"),
		MONUMENT("Ozeanmonument", 0x4DD0E1, Dim.OVERWORLD, "monument"),
		DESERT_PYRAMID("Wüstentempel", 0xFFD54F, Dim.OVERWORLD, "desert_pyramid"),
		JUNGLE_PYRAMID("Dschungeltempel", 0x9CCC65, Dim.OVERWORLD, "jungle_pyramid"),
		OUTPOST("Plünderer-Außenposten", 0x90A4AE, Dim.OVERWORLD, "pillager_outpost"),
		SWAMP_HUT("Hexenhütte", 0x7E57C2, Dim.OVERWORLD, "swamp_hut"),
		IGLOO("Iglu", 0xE3F2FD, Dim.OVERWORLD, "igloo"),
		SHIPWRECK("Schiffswrack", 0xA1887F, Dim.OVERWORLD, "shipwreck", "shipwreck_beached"),
		OCEAN_RUIN("Ozeanruine", 0x4FC3F7, Dim.OVERWORLD, "ocean_ruin_cold", "ocean_ruin_warm"),
		BURIED_TREASURE("Vergrabener Schatz", 0xFFCA28, Dim.OVERWORLD, "buried_treasure"),
		TRAIL_RUINS("Pfadruinen", 0xD7A86E, Dim.OVERWORLD, "trail_ruins"),
		MINESHAFT("Mine", 0xBCAAA4, Dim.OVERWORLD, "mineshaft", "mineshaft_mesa"),
		RUINED_PORTAL("Portalruine", 0xB388FF, Dim.OVERWORLD, "ruined_portal", "ruined_portal_desert",
			"ruined_portal_jungle", "ruined_portal_swamp", "ruined_portal_mountain", "ruined_portal_ocean"),
		FORTRESS("Netherfestung", 0xE53935, Dim.NETHER, "fortress"),
		BASTION("Bastion", 0x424242, Dim.NETHER, "bastion_remnant"),
		NETHER_PORTAL_RUIN("Portalruine (Nether)", 0xB388FF, Dim.NETHER, "ruined_portal_nether"),
		END_CITY("Endstadt", 0xCE93D8, Dim.END, "end_city");

		final String label;
		final int rgb;
		final Dim dim;
		final String[] ids;

		Type(String label, int rgb, Dim dim, String... ids) {
			this.label = label;
			this.rgb = rgb;
			this.dim = dim;
			this.ids = ids;
		}

		static List<ListSetting.Option> options() {
			List<ListSetting.Option> options = new ArrayList<>();
			for (Type t : values()) {
				options.add(new ListSetting.Option(t.label, t.rgb));
			}
			return options;
		}

		static Type byLabel(String label) {
			for (Type t : values()) {
				if (t.label.equals(label)) {
					return t;
				}
			}
			return VILLAGE;
		}
	}

	private record Found(Type type, int x, int z) {
	}

	public final ListSetting structure = add(new ListSetting("Struktur",
		"Welche Struktur gesucht wird. Der Stern stellt sie nach oben.", false, Set.of("Dorf"), Type::options));
	public final NumberSetting count = add(
		new NumberSetting("Anzahl", "So viele der nächsten Strukturen zeigen.", 3, 1, 10, 1));
	public final NumberSetting radius = add(
		new NumberSetting("Suchweite", "Wie weit höchstens gesucht wird.", 10000, 1000, 30000, 1000).suffix("m"));
	public final BoolSetting beam = add(new BoolSetting("Strahl", "Lichtstrahl über der Struktur.", true));
	public final BoolSetting tracer = add(new BoolSetting("Tracer", "Dünne Linien vom Fadenkreuz zu den Strukturen.", true));
	public final BoolSetting label = add(new BoolSetting("Name", "Name und Entfernung auf dem Bildschirm.", true));
	public final BoolSetting autoUpdate = add(new BoolSetting("Neu suchen beim Laufen",
		"Sucht neu, wenn du dich weit bewegt hast.", true));
	public final BoolSetting waypoint = add(new BoolSetting("Als Wegpunkt speichern",
		"Jeden Fund als Wegpunkt speichern (Waypoints-Modul zeigt ihn).", false));

	/** Nach Entfernung sortiert. */
	private List<Found> found = List.of();
	private StructureSearch searching;
	/** Schon als Wegpunkt gespeicherte Funde, damit beim Nachsuchen keine doppelten entstehen. */
	private final Set<Found> saved = new HashSet<>();
	private String lastKey = "";
	private double originX;
	private double originZ;

	public StructureFinder() {
		super("Struktur-Suche", "Findet die nächsten Strukturen wie Dorf, Festung oder Antike Stadt. Nur im Einzelspieler.",
			Category.RENDER);
	}

	@Override
	protected void onEnable() {
		found = List.of();
		lastKey = "";
	}

	@Override
	protected void onDisable() {
		stopSearch();
		found = List.of();
	}

	private void stopSearch() {
		if (searching != null) {
			searching.cancel();
			searching = null;
		}
	}

	private static Dim currentDim(Level level) {
		var key = level.dimension();
		if (Level.NETHER.equals(key)) {
			return Dim.NETHER;
		}
		if (Level.END.equals(key)) {
			return Dim.END;
		}
		return Dim.OVERWORLD;
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			return;
		}
		IntegratedServer server = mc.getSingleplayerServer();
		if (server == null) {
			Chat.info("Struktur-Suche geht nur im Einzelspieler. Server schicken den Seed nicht an den Client.");
			setEnabled(false);
			return;
		}
		Type type = Type.byLabel(structure.getDisplay());
		String key = type.name() + "|" + mc.level.dimension().identifier() + "|" + radius.getInt()
			+ "|" + count.getInt();
		boolean moved = false;
		if (autoUpdate.isOn() && searching == null) {
			double dx = mc.player.getX() - originX;
			double dz = mc.player.getZ() - originZ;
			moved = dx * dx + dz * dz > 256 * 256;
		}
		if (!key.equals(lastKey) || moved) {
			boolean announce = !key.equals(lastKey);
			lastKey = key;
			search(server, type, announce);
		}
	}

	private void search(IntegratedServer server, Type type, boolean announce) {
		stopSearch();
		Dim dim = currentDim(mc.level);
		// Beim Nachsuchen unterwegs bleiben die alten Funde stehen, bis die neuen da sind
		if (announce) {
			found = List.of();
		}
		originX = mc.player.getX();
		originZ = mc.player.getZ();
		if (type.dim != dim) {
			if (announce) {
				Chat.info("%s gibt es nur %s.", Lang.tr(type.label), Lang.tr(type.dim.text));
			}
			return;
		}
		int range = radius.getInt();
		searching = new StructureSearch(server, mc.level.dimension(), type.ids, mc.player.blockPosition(), range,
			count.getInt(), result -> mc.execute(() -> onResult(result, type, range, announce)));
		searching.start();
	}

	private void onResult(StructureSearch.Result result, Type type, int range, boolean announce) {
		if (result.search() != searching) {
			return; // inzwischen ausgeschaltet oder etwas anderes gesucht
		}
		searching = null;
		if (mc.player == null) {
			return;
		}
		List<Found> list = new ArrayList<>();
		for (BlockPos pos : result.positions()) {
			list.add(new Found(type, pos.getX(), pos.getZ()));
		}
		found = list;
		if (announce && list.isEmpty()) {
			Chat.info("Keine Struktur \"%s\" im Umkreis von %s Blöcken gefunden.", Lang.tr(type.label), range);
		}
		for (Found f : list) {
			if (announce) {
				Chat.info("§e%s§r bei §eX %s Z %s§r (%s Blöcke).", Lang.tr(type.label), f.x(), f.z(), Math.round(horizontalDistance(f)));
			}
			if (waypoint.isOn() && saved.add(f)) {
				WaypointManager.addAt(type.label, f.x(), (int) Math.floor(mc.player.getY()), f.z());
			}
		}
	}

	private double horizontalDistance(Found f) {
		double dx = f.x() + 0.5 - mc.player.getX();
		double dz = f.z() + 0.5 - mc.player.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}

	@Override
	public void onRender3D(Render3D r) {
		if (!inGame()) {
			return;
		}
		for (Found f : found) {
			drawInWorld(r, f);
		}
	}

	private void drawInWorld(Render3D r, Found f) {
		double cx = f.x() + 0.5;
		double cz = f.z() + 0.5;
		if (beam.isOn()) {
			double bottom = mc.level.getMinY();
			double top = bottom + mc.level.getHeight();
			r.line(new Vec3(cx, bottom, cz), new Vec3(cx, top, cz), (170 << 24) | f.type().rgb, 2f, true);
		}
		if (tracer.isOn()) {
			r.tracer(new Vec3(cx, mc.player.getY() + 1, cz), f.type().rgb);
		}
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float pt) {
		if (!inGame() || !label.isOn()) {
			return;
		}
		Projection.Projector projector = Projection.create(g.guiWidth(), g.guiHeight());
		QuadBatch batch = QuadBatch.begin();
		// Nächste zuletzt, damit ihr Schild oben liegt
		for (Found f : found.reversed()) {
			drawLabel(batch, projector, f);
		}
		batch.end(g);
	}

	private void drawLabel(QuadBatch batch, Projection.Projector projector, Found f) {
		double[] s = projector.project(f.x() + 0.5, mc.player.getY() + 6, f.z() + 0.5);
		if (s == null) {
			return;
		}
		double dist = horizontalDistance(f);
		String distText = dist >= 1000 ? String.format(Locale.ROOT, "%.1f km", dist / 1000.0) : Math.round(dist) + "m";
		batch.label(new LabelText().set(Lang.tr(f.type().label), distText), (float) s[0], (float) s[1], 1f, f.type().rgb);
	}
}
