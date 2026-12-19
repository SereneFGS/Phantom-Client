package dev.tryhide.client.modules.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.datafixers.util.Pair;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.TryhideClient;
import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.render.Projection;
import dev.tryhide.client.render.Render3D;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;
import dev.tryhide.client.util.Chat;
import dev.tryhide.client.waypoints.WaypointManager;

/**
 * Findet die nächste Struktur (Dorf, Festung, Antike Stadt usw.). Nur im Einzelspieler, weil der Server den Seed nicht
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

		static String[] labels() {
			Type[] values = values();
			String[] out = new String[values.length];
			for (int i = 0; i < values.length; i++) {
				out[i] = values[i].label;
			}
			return out;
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

	public final ModeSetting structure = add(new ModeSetting("Struktur", "Welche Struktur gesucht wird.", "Dorf",
		Type.labels()));
	public final NumberSetting radius = add(
		new NumberSetting("Suchradius", "Wie weit gesucht wird.", 100, 25, 200, 25).suffix(" Chunks"));
	public final BoolSetting beam = add(new BoolSetting("Strahl", "Lichtstrahl über der Struktur.", true));
	public final BoolSetting tracer = add(new BoolSetting("Tracer", "Linie vom Fadenkreuz zur Struktur.", true));
	public final BoolSetting label = add(new BoolSetting("Name", "Name und Entfernung auf dem Bildschirm.", true));
	public final BoolSetting autoUpdate = add(new BoolSetting("Neu suchen beim Laufen",
		"Sucht neu, wenn du dich weit bewegt hast.", true));
	public final BoolSetting waypoint = add(new BoolSetting("Als Wegpunkt speichern",
		"Jeden Fund als Wegpunkt speichern (Waypoints-Modul zeigt ihn).", false));

	private volatile Found found;
	private volatile boolean searching;
	private int token;
	private String lastKey = "";
	private double originX;
	private double originZ;

	public StructureFinder() {
		super("Struktur-Suche", "Findet die nächste Struktur wie Dorf, Festung oder Antike Stadt. Nur im Einzelspieler.",
			Category.RENDER);
	}

	@Override
	public String getSuffix() {
		return structure.get();
	}

	@Override
	protected void onEnable() {
		found = null;
		lastKey = "";
	}

	@Override
	protected void onDisable() {
		found = null;
		searching = false;
		token++;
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
		Type type = Type.byLabel(structure.get());
		String key = type.name() + "|" + mc.level.dimension().identifier() + "|" + radius.getInt();
		boolean moved = false;
		if (autoUpdate.isOn() && !searching) {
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
		Dim dim = currentDim(mc.level);
		found = null;
		originX = mc.player.getX();
		originZ = mc.player.getZ();
		if (type.dim != dim) {
			searching = false;
			if (announce) {
				Chat.info(type.label + " gibt es nur " + type.dim.text + ".");
			}
			return;
		}
		ResourceKey<Level> dimension = mc.level.dimension();
		BlockPos origin = mc.player.blockPosition();
		int searchRadius = radius.getInt();
		int myToken = ++token;
		searching = true;
		server.execute(() -> {
			Found result = null;
			try {
				ServerLevel level = server.getLevel(dimension);
				if (level != null) {
					Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
					List<Holder<Structure>> holders = new ArrayList<>();
					for (String id : type.ids) {
						registry.get(ResourceKey.create(Registries.STRUCTURE, Identifier.withDefaultNamespace(id)))
							.ifPresent(holders::add);
					}
					if (!holders.isEmpty()) {
						Pair<BlockPos, Holder<Structure>> pair = level.getChunkSource().getGenerator()
							.findNearestMapStructure(level, HolderSet.direct(holders), origin, searchRadius, false);
						if (pair != null) {
							BlockPos pos = pair.getFirst();
							result = new Found(type, pos.getX(), pos.getZ());
						}
					}
				}
			} catch (RuntimeException e) {
				TryhideClient.LOGGER.warn("Struktur-Suche fehlgeschlagen", e);
			}
			Found finalResult = result;
			mc.execute(() -> onResult(myToken, finalResult, type, searchRadius, announce));
		});
	}

	private void onResult(int myToken, Found result, Type type, int searchRadius, boolean announce) {
		if (myToken != token || !isEnabled()) {
			return;
		}
		searching = false;
		found = result;
		if (result == null) {
			if (announce) {
				Chat.info("Kein " + type.label + " im Umkreis von " + searchRadius + " Chunks gefunden.");
			}
			return;
		}
		if (mc.player == null) {
			return;
		}
		long dist = Math.round(horizontalDistance(result));
		if (announce) {
			Chat.info("\u00a7e" + type.label + "\u00a7r gefunden bei \u00a7eX " + result.x() + " Z " + result.z()
				+ "\u00a7r (" + dist + " Blöcke).");
		}
		if (waypoint.isOn()) {
			WaypointManager.addAt(type.label, result.x(), (int) Math.floor(mc.player.getY()), result.z());
		}
	}

	private double horizontalDistance(Found f) {
		double dx = f.x() + 0.5 - mc.player.getX();
		double dz = f.z() + 0.5 - mc.player.getZ();
		return Math.sqrt(dx * dx + dz * dz);
	}

	@Override
	public void onRender3D(Render3D r) {
		Found f = found;
		if (f == null || !inGame()) {
			return;
		}
		int color = (200 << 24) | f.type().rgb;
		double cx = f.x() + 0.5;
		double cz = f.z() + 0.5;
		if (beam.isOn()) {
			double bottom = mc.level.getMinY();
			double top = bottom + mc.level.getHeight();
			r.line(new Vec3(cx, bottom, cz), new Vec3(cx, top, cz), color, 4f, true);
		}
		if (tracer.isOn()) {
			r.tracer(new Vec3(cx, mc.player.getY() + 1, cz), color, 1.5f);
		}
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float pt) {
		if (!inGame() || !label.isOn()) {
			return;
		}
		Found f = found;
		if (f == null) {
			return;
		}
		Projection.Projector projector = Projection.create(g.guiWidth(), g.guiHeight());
		double[] s = projector.project(f.x() + 0.5, mc.player.getY() + 6, f.z() + 0.5);
		if (s == null) {
			return;
		}
		Font font = mc.font;
		double dist = horizontalDistance(f);
		String distText = dist >= 1000 ? String.format(Locale.ROOT, "%.1f km", dist / 1000.0) : Math.round(dist) + "m";
		String text = f.type().label + " \u00a77" + distText;
		int bw = font.width(text) + 6;
		int x = (int) s[0] - bw / 2;
		int y = (int) s[1];
		g.fill(x, y - 12, x + bw, y, 0xB0101014);
		g.fill(x, y - 1, x + bw, y, 0xFF000000 | f.type().rgb);
		g.text(font, text, x + 3, y - 10, 0xFFFFFFFF, true);
	}
}
