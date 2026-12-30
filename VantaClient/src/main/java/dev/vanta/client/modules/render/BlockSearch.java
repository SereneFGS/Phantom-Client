package dev.vanta.client.modules.render;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import dev.vanta.client.blocksearch.BlockColors;
import dev.vanta.client.blocksearch.BlockSearchList;
import dev.vanta.client.gui.BlocksScreen;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.render.Render3D;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ColorSetting;
import dev.vanta.client.setting.ListSetting;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.ChunkScanner;
import dev.vanta.client.util.FakeStorage;
import dev.vanta.client.util.ProvenStorage;
import dev.vanta.client.modules.client.Performance;
import dev.vanta.client.setting.Setting;
import net.minecraft.world.phys.Vec3;

/**
 * Sucht Blöcke in den geladenen Chunks und markiert sie durch Wände. Gewählt werden sie im Fenster
 * {@link BlocksScreen} oder mit /bsuche add <Block>.
 *
 * Einige Einträge sind fest (Spawner, Shulkerkisten usw.) und haben eine eigene Farbe. Jeder andere Block steht mit
 * seiner ID in {@link BlockSearchList}. Eine ID dort geht dem festen Eintrag vor: Ist sie nicht ausgewählt, ist der
 * Block vom Eintrag ausgenommen.
 */
public class BlockSearch extends Module {
	/** Fester Eintrag der Liste. Seine Farbe ist einstellbar, solange er ausgewählt ist. */
	private static final class Entry {
		final String name;
		final ColorSetting color;
		final Predicate<String> matcher;

		Entry(String name, int rgb, Predicate<String> matcher) {
			this.name = name;
			this.color = new ColorSetting(name + " Farbe", "Farbe der Markierung.", 0xFF000000 | rgb);
			this.matcher = matcher;
		}
	}

	/** name: Eintrag in der Liste, bei eigenen Blöcken der Name des Blocks. */
	private record Hit(BlockPos pos, Entry entry, String name, Block block) {
	}

	private record Shown(AABB box, int rgb) {
	}

	private final List<Entry> entries = new ArrayList<>();
	public final ListSetting blocks = add(new ListSetting("Blöcke",
		"Welche Blöcke gesucht werden. Ein Klick öffnet das Fenster mit allen Blöcken, sortiert nach Erzen, Lager und mehr.", true,
		Set.of("Spawner", "Trial-Spawner", "Endportal-Rahmen", "Endportal", "Shulkerkisten", "Leuchtfeuer", "Drachenei"),
		this::options).window(BlocksScreen::new));
	public final BoolSetting blockColors = add(new BoolSetting("Blockfarben",
		"Jeder Block bekommt eine passende eigene Farbe. Aus: alle in der Farbe unter „Eigene Blöcke Farbe“.", true));
	public final BoolSetting hideDecoys = add(new BoolSetting("Falsche Blöcke ausblenden",
		"Server mit Anti-Xray füllen den Stein mit falschen Erzen. An: Dort zählen nur freiliegende und vom Server bestätigte Blöcke. Eingemauerte Köder-Kisten und -Spawner fallen auch weg.", true));
	public final BoolSetting onlyProven = add(new BoolSetting("Unterirdisch nur geprüfte",
		"Täuscht der Server unter der Erde Basen vor, erscheinen Kisten und Spawner dort erst, wenn du nah dran warst und sie noch da sind. Auf anderen Servern ändert sich nichts.", true));
	public final NumberSetting tracerCount = add(new NumberSetting("Tracer-Anzahl",
		"Linien vom Fadenkreuz zu so vielen der nächsten Funde. 0 = keine.", 3, 0, 20, 1));
	public final ModeSetting mode = add(
		new ModeSetting("Modus", "Wie die Blöcke markiert werden.", "Beides", "Umriss", "Füllung", "Beides"));
	public final NumberSetting fillAlpha = add(new NumberSetting("Füllung", "Deckkraft der Füllung.", 50, 5, 255, 5))
		.visibleWhen(() -> !mode.is("Umriss"));
	public final NumberSetting outlineAlpha = add(new NumberSetting("Umriss", "Deckkraft der Linien.", 230, 20, 255, 5))
		.visibleWhen(() -> !mode.is("Füllung"));
	public final NumberSetting lineWidth = add(
		new NumberSetting("Linienstärke", "Dicke der Umrisse in Pixeln.", 1.0, 0.5, 6.0, 0.5).suffix("px"))
		.visibleWhen(() -> !mode.is("Füllung"));
	public final BoolSetting realShulkerColor = add(new BoolSetting("Shulker-Echtfarbe",
		"Shulkerkisten in ihrer eingefärbten Farbe.", true));
	public final NumberSetting chunkRange = add(
		new NumberSetting("Reichweite", "Suchradius in Chunks.", 6, 1, 16, 1).suffix(" Chunks"));
	public final NumberSetting maxShown = add(new NumberSetting("Max. Anzahl",
		"Höchstens so viele Blöcke gleichzeitig zeigen (nächste zuerst).", 1000, 50, 5000, 50));

	private final Entry shulkers;
	private final Entry custom;

	/** Mehr, als Erzadern pro 16er-Würfel normalerweise haben. Begrenzt Massenblöcke wie Stein. */
	private static final int SAME_BLOCK_LIMIT = 256;
	private static final Object NONE = new Object();
	private final Map<Block, Object> blockCache = new ConcurrentHashMap<>();
	private int cacheVersion = -1;

	private final ChunkScanner<Hit> scanner = new ChunkScanner<>(state -> entryOf(state.getBlock()) != null, this::hit, SAME_BLOCK_LIMIT);
	private List<Shown> visible = List.of();
	private int sortTimer;
	private int shownChanges = -1;
	private int shownSettings = -1;
	private Vec3 sortedAt = Vec3.ZERO;

	public BlockSearch() {
		super("Block-Suche", "Markiert beliebige Blöcke durch Wände: Erze, Kisten, Spawner und alle anderen. Auswahl unter „Blöcke“.",
			Category.RENDER);
		entry("Spawner", 0xFF1744, p -> p.equals("spawner"));
		entry("Trial-Spawner", 0xFF9100, p -> p.equals("trial_spawner"));
		entry("Tresore", 0xFFD54F, p -> p.equals("vault"));
		entry("Endportal-Rahmen", 0x66BB6A, p -> p.equals("end_portal_frame"));
		entry("Endportal", 0x26C6DA, p -> p.equals("end_portal") || p.equals("end_gateway"));
		entry("Netherportal", 0xB388FF, p -> p.equals("nether_portal"));
		shulkers = entry("Shulkerkisten", 0xAB47BC, p -> p.endsWith("shulker_box"));
		entry("Betten", 0xEF5350, p -> p.endsWith("_bed"));
		entry("Leuchtfeuer", 0x80DEEA, p -> p.equals("beacon"));
		entry("Ambosse", 0x9E9E9E, p -> p.endsWith("anvil"));
		entry("Verzauberungstisch", 0x7C4DFF, p -> p.equals("enchanting_table"));
		entry("Knospender Amethyst", 0xCE93D8, p -> p.equals("budding_amethyst"));
		entry("Drachenei", 0x8E24AA, p -> p.equals("dragon_egg"));
		entry("Antiker Schutt", 0xA1665E, p -> p.equals("ancient_debris"));
		entry("Diamanterz", 0x4DE8E0, p -> p.endsWith("diamond_ore"));
		custom = entry("Eigene Blöcke", 0xFFFFFF, p -> false);
		for (Entry e : entries) {
			add(e.color).visibleWhen(() -> e == custom ? !blockColors.isOn() && !BlockSearchList.ids().isEmpty() : blocks.isSelected(e.name));
		}
	}

	/** Feste Einträge und danach die eigenen Blöcke aus /bsuche, jeder einzeln wählbar. */
	private List<ListSetting.Option> options() {
		List<ListSetting.Option> options = new ArrayList<>();
		for (Entry e : entries) {
			if (e != custom) {
				options.add(new ListSetting.Option(e.name, e.color.getRgb()));
			}
		}
		for (String id : BlockSearchList.ids().stream().sorted().toList()) {
			options.add(new ListSetting.Option(customName(id), custom.color.getRgb()));
		}
		return options;
	}

	/** "minecraft:diamond_block" steht als "diamond_block" in der Liste. */
	public static String customName(String id) {
		return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
	}

	private boolean customWereOn;

	private static String idOf(Block block) {
		return BuiltInRegistries.BLOCK.getKey(block).toString();
	}

	/** Fester Eintrag für den Block, unabhängig von der eigenen Liste. null = keiner */
	private Entry fixedEntry(String path) {
		for (Entry e : entries) {
			if (e.matcher.test(path)) {
				return e;
			}
		}
		return null;
	}

	/** Wird der Block gerade gesucht? */
	public boolean isSearched(Block block) {
		String id = idOf(block);
		if (BlockSearchList.ids().contains(id)) {
			return blocks.isSelected(customName(id));
		}
		Entry e = fixedEntry(BuiltInRegistries.BLOCK.getKey(block).getPath());
		return e != null && blocks.isSelected(e.name);
	}

	/**
	 * Schaltet Blöcke ein oder aus. Enthält die Auswahl alle Blöcke eines festen Eintrags, wechselt der Eintrag selbst
	 * und behält so seine Farbe.
	 */
	public void setSearched(Collection<Block> changed, boolean on) {
		Set<Block> wanted = Set.copyOf(changed);
		Map<Entry, List<Block>> fixed = new HashMap<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			Entry e = fixedEntry(BuiltInRegistries.BLOCK.getKey(block).getPath());
			if (e != null) {
				fixed.computeIfAbsent(e, k -> new ArrayList<>()).add(block);
			}
		}
		Set<String> selected = new HashSet<>(blocks.get());
		List<String> add = new ArrayList<>();
		List<String> remove = new ArrayList<>();
		for (Block block : wanted) {
			String id = idOf(block);
			Entry e = fixedEntry(BuiltInRegistries.BLOCK.getKey(block).getPath());
			boolean whole = e != null && wanted.containsAll(fixed.get(e));
			// Reicht der feste Eintrag, braucht der Block keinen eigenen
			boolean own = !whole && on != (e != null && blocks.isSelected(e.name));
			if (whole) {
				if (on) {
					selected.add(e.name);
				} else {
					selected.remove(e.name);
				}
			}
			(own ? add : remove).add(id);
			if (own && on) {
				selected.add(customName(id));
			} else {
				selected.remove(customName(id));
			}
		}
		BlockSearchList.change(add, remove);
		blocks.set(Set.copyOf(selected));
	}

	/** Farbe, in der der Block markiert wird. */
	public int colorOf(Block block) {
		Object entry = BlockSearchList.ids().contains(idOf(block)) ? custom
			: fixedEntry(BuiltInRegistries.BLOCK.getKey(block).getPath());
		return colorOf(entry == null ? custom : (Entry) entry, block);
	}

	/** Früher hatte jeder Block einen eigenen Schalter. */
	@Override
	public void migrate(JsonObject settings) {
		if (!settings.has(blockColors.getName()) && !custom.color.isDefault()) {
			blockColors.set(false); // eine selbst gewählte Farbe bleibt
		}
		if (settings.has(blocks.getName())) {
			return;
		}
		for (Entry e : entries) {
			if (!settings.has(e.name) || !settings.get(e.name).isJsonPrimitive()) {
				continue;
			}
			boolean on = settings.get(e.name).getAsBoolean();
			if (e == custom) {
				customWereOn = on;
			} else {
				blocks.setSelected(e.name, on);
			}
		}
	}

	/** Nach dem Laden der eigenen Blöcke: wählt sie aus, wenn sie früher eingeschaltet waren. */
	public void migrateCustomBlocks() {
		if (customWereOn) {
			customWereOn = false;
			for (String id : BlockSearchList.ids()) {
				blocks.setSelected(customName(id), true);
			}
		}
	}

	private Entry entry(String name, int rgb, Predicate<String> matcher) {
		Entry e = new Entry(name, rgb, matcher);
		entries.add(e);
		return e;
	}

	@Override
	protected void onDisable() {
		scanner.stop();
		visible = List.of();
	}

	/** Zu welchem Eintrag gehört der Block? null = gar keiner. Wird aus dem Such-Thread aufgerufen. */
	private Entry entryOf(Block block) {
		Object cached = blockCache.get(block);
		if (cached != null) {
			return cached == NONE ? null : (Entry) cached;
		}
		var key = BuiltInRegistries.BLOCK.getKey(block);
		String path = key.getPath();
		Entry found = null;
		if (BlockSearchList.ids().contains(key.toString())) {
			found = custom;
		} else {
			found = fixedEntry(path);
		}
		blockCache.put(block, found == null ? NONE : found);
		return found;
	}

	/** Wird aus dem Such-Thread aufgerufen. */
	private Hit hit(BlockPos pos, BlockState state) {
		Entry e = entryOf(state.getBlock());
		String name = e == custom ? customName(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()) : e.name;
		return new Hit(pos, e, name, state.getBlock());
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			onDisable();
			return;
		}
		int listVersion = BlockSearchList.version();
		if (listVersion != cacheVersion) {
			cacheVersion = listVersion;
			blockCache.clear();
			scanner.clear();
		}
		scanner.setHideDecoys(hideDecoys.isOn());
		scanner.tick(chunkRange.getInt());
		if (--sortTimer > 0) {
			return;
		}
		sortTimer = Performance.searchTicks();
		Vec3 pos = mc.player.position();
		if (shownChanges != scanner.changes() + ProvenStorage.version() || shownSettings != Setting.version() || pos.distanceToSqr(sortedAt) > 4) {
			shownChanges = scanner.changes() + ProvenStorage.version();
			shownSettings = Setting.version();
			sortedAt = pos;
			rebuildVisible();
		}
	}

	private int colorOf(Entry entry, Block block) {
		if (entry == shulkers && realShulkerColor.isOn() && block instanceof ShulkerBoxBlock sb) {
			var dye = sb.getColor();
			if (dye != null) {
				return dye.getTextureDiffuseColor() & 0xFFFFFF;
			}
		}
		return entry == custom && blockColors.isOn() ? BlockColors.of(block) : entry.color.getRgb();
	}

	private void rebuildVisible() {
		double px = mc.player.getX();
		double py = mc.player.getY();
		double pz = mc.player.getZ();
		int max = maxShown.getInt();
		List<Near<List<Hit>>> chunks = new ArrayList<>();
		scanner.byChunk().forEach((key, hits) -> chunks.add(new Near<>(chunkDistSq(key, px, pz), hits)));
		chunks.sort(Comparator.comparingDouble(Near::distance));
		// Die nächsten Funde, der fernste liegt vorne. Bei Massenblöcken reichen dafür die Chunks direkt am Spieler
		PriorityQueue<Near<Hit>> nearest = new PriorityQueue<>(Comparator.<Near<Hit>>comparingDouble(Near::distance).reversed());
		for (Near<List<Hit>> chunk : chunks) {
			if (nearest.size() >= max && chunk.distance() >= nearest.peek().distance()) {
				break;
			}
			for (Hit h : chunk.value()) {
				double distance = distSq(h.pos(), px, py, pz);
				if (nearest.size() >= max && distance >= nearest.peek().distance() || !blocks.isSelected(h.name())) {
					continue;
				}
				if (onlyProven.isOn() && FakeStorage.isStorage(h.block()) && ProvenStorage.isUnproven(h.pos())) {
					continue;
				}
				nearest.add(new Near<>(distance, h));
				if (nearest.size() > max) {
					nearest.poll();
				}
			}
		}
		List<Near<Hit>> sorted = new ArrayList<>(nearest);
		sorted.sort(Comparator.comparingDouble(Near::distance));
		List<Shown> shown = new ArrayList<>(sorted.size());
		for (Near<Hit> near : sorted) {
			Hit h = near.value();
			shown.add(new Shown(new AABB(h.pos()), colorOf(h.entry(), h.block())));
		}
		visible = shown;
	}

	private record Near<V>(double distance, V value) {
	}

	/** Kleinster möglicher Abstand eines Blocks in diesem Chunk, ohne die Höhe. */
	private static double chunkDistSq(long key, double x, double z) {
		double minX = ChunkPos.getX(key) * 16 + 0.5;
		double minZ = ChunkPos.getZ(key) * 16 + 0.5;
		double dx = x - Math.clamp(x, minX, minX + 15);
		double dz = z - Math.clamp(z, minZ, minZ + 15);
		return dx * dx + dz * dz;
	}

	private static double distSq(BlockPos pos, double x, double y, double z) {
		double dx = pos.getX() + 0.5 - x;
		double dy = pos.getY() + 0.5 - y;
		double dz = pos.getZ() + 0.5 - z;
		return dx * dx + dy * dy + dz * dz;
	}

	@Override
	public void onRender3D(Render3D r) {
		if (visible.isEmpty()) {
			return;
		}
		boolean outline = !mode.is("Füllung");
		boolean fill = !mode.is("Umriss");
		int fa = fillAlpha.getInt();
		int oa = outlineAlpha.getInt();
		float width = lineWidth.getFloat();
		for (Shown s : visible) {
			r.box(s.box(), fill ? (fa << 24) | s.rgb() : 0, outline ? (oa << 24) | s.rgb() : 0, width, true);
		}
		// visible ist nach Entfernung sortiert
		for (int i = 0; i < visible.size() && i < tracerCount.getInt(); i++) {
			r.tracer(visible.get(i).box().getCenter(), visible.get(i).rgb());
		}
	}
}
