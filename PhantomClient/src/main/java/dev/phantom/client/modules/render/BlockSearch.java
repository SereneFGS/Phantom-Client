package dev.phantom.client.modules.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Predicate;

import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;

import dev.phantom.client.PhantomClient;
import dev.phantom.client.blocksearch.BlockSearchList;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ColorSetting;
import dev.phantom.client.setting.ListSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Sucht bestimmte Blöcke (Spawner, Portale, Shulker usw.) in den geladenen Chunks und markiert sie durch Wände.
 * Eigene Blöcke: /bsuche add <Block>
 */
public class BlockSearch extends Module {
	/** Fester Eintrag der Liste. Seine Farbe ist einstellbar, solange er ausgewählt ist. */
	private static final class Entry {
		final String name;
		final ColorSetting color;
		final Predicate<String> matcher;

		Entry(String name, int rgb, Predicate<String> matcher) {
			this.name = name;
			this.color = new ColorSetting(name + " Farbe", "", 0xFF000000 | rgb);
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
		"Welche Blöcke gesucht werden. Der Stern stellt einen Block nach oben. Eigene Blöcke: /bsuche add <Block>", true,
		Set.of("Spawner", "Trial-Spawner", "Endportal-Rahmen", "Endportal", "Shulkerkisten", "Leuchtfeuer", "Drachenei"),
		this::options));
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

	private static final Object NONE = new Object();
	private final Map<Block, Object> blockCache = new ConcurrentHashMap<>();
	private int cacheVersion = -1;

	private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Phantom-BlockSearch");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	private final Map<Long, List<Hit>> results = new ConcurrentHashMap<>();
	private final Map<Long, Long> scannedAt = new HashMap<>();
	private Future<?> running;
	private Object lastLevel;
	private List<Shown> visible = new ArrayList<>();
	private int sortTimer;

	public BlockSearch() {
		super("Block-Suche", "Markiert Spawner, Portale, Shulker und mehr durch Wände. Eigene Blöcke: /bsuche add <Block>",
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
			add(e.color).visibleWhen(() -> e == custom ? !BlockSearchList.ids().isEmpty() : blocks.isSelected(e.name));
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

	/** Früher hatte jeder Block einen eigenen Schalter. */
	@Override
	public void migrate(JsonObject settings) {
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
	public String getSuffix() {
		return Integer.toString(visible.size());
	}

	@Override
	protected void onEnable() {
		clear();
	}

	@Override
	protected void onDisable() {
		clear();
	}

	private void clear() {
		if (running != null) {
			running.cancel(true);
			running = null;
		}
		results.clear();
		scannedAt.clear();
		visible = new ArrayList<>();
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
			for (Entry e : entries) {
				if (e.matcher.test(path)) {
					found = e;
					break;
				}
			}
		}
		blockCache.put(block, found == null ? NONE : found);
		return found;
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			clear();
			return;
		}
		if (lastLevel != mc.level) {
			lastLevel = mc.level;
			clear();
		}
		int listVersion = BlockSearchList.version();
		if (listVersion != cacheVersion) {
			cacheVersion = listVersion;
			blockCache.clear();
			clear();
		}

		ChunkPos center = mc.player.chunkPosition();
		int r = chunkRange.getInt();

		results.keySet().removeIf(key -> isFar(key, center, r));
		scannedAt.keySet().removeIf(key -> !results.containsKey(key) && isFar(key, center, r));

		if (running == null || running.isDone()) {
			long now = System.currentTimeMillis();
			LevelChunk next = null;
			long nextKey = 0;
			double best = Double.MAX_VALUE;
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) {
					int cx = center.x() + dx;
					int cz = center.z() + dz;
					if (!mc.level.hasChunk(cx, cz)) {
						continue;
					}
					long key = key(cx, cz);
					Long at = scannedAt.get(key);
					if (at != null && now - at < 6000) {
						continue;
					}
					double d = dx * dx + dz * dz + (at == null ? 0 : 1000);
					if (d < best) {
						best = d;
						next = mc.level.getChunk(cx, cz);
						nextKey = key;
					}
				}
			}
			if (next != null) {
				scannedAt.put(nextKey, now);
				final LevelChunk chunk = next;
				final long k = nextKey;
				running = executor.submit(() -> {
					try {
						results.put(k, scan(chunk));
					} catch (RuntimeException e) {
						PhantomClient.LOGGER.debug("Block-Suche fehlgeschlagen", e);
					}
				});
			}
		}

		if (--sortTimer <= 0) {
			sortTimer = 10;
			rebuildVisible();
		}
	}

	private static boolean isFar(long key, ChunkPos center, int r) {
		int cx = (int) (key & 0xFFFFFFFFL);
		int cz = (int) (key >>> 32);
		return Math.abs(cx - center.x()) > r + 1 || Math.abs(cz - center.z()) > r + 1;
	}

	private static long key(int cx, int cz) {
		return (cx & 0xFFFFFFFFL) | ((long) cz << 32);
	}

	private List<Hit> scan(LevelChunk chunk) {
		List<Hit> hits = new ArrayList<>();
		LevelChunkSection[] sections = chunk.getSections();
		int baseX = chunk.getPos().getMinBlockX();
		int baseZ = chunk.getPos().getMinBlockZ();
		int minY = chunk.getMinY();
		for (int i = 0; i < sections.length; i++) {
			if (Thread.currentThread().isInterrupted()) {
				return hits;
			}
			LevelChunkSection section = sections[i];
			if (section == null || section.hasOnlyAir() || !section.maybeHas(s -> entryOf(s.getBlock()) != null)) {
				continue;
			}
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = section.getBlockState(x, y, z);
						Entry e = entryOf(state.getBlock());
						if (e != null) {
							String name = e == custom
								? customName(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()) : e.name;
							hits.add(new Hit(new BlockPos(baseX + x, minY + i * 16 + y, baseZ + z), e, name, state.getBlock()));
						}
					}
				}
			}
		}
		return hits;
	}

	private int colorOf(Hit h) {
		if (h.entry() == shulkers && realShulkerColor.isOn() && h.block() instanceof ShulkerBoxBlock sb) {
			var dye = sb.getColor();
			if (dye != null) {
				return dye.getTextureDiffuseColor() & 0xFFFFFF;
			}
		}
		return h.entry().color.getRgb();
	}

	private void rebuildVisible() {
		List<Hit> all = new ArrayList<>();
		for (List<Hit> list : results.values()) {
			for (Hit h : list) {
				if (blocks.isSelected(h.name())) {
					all.add(h);
				}
			}
		}
		double px = mc.player.getX();
		double py = mc.player.getY();
		double pz = mc.player.getZ();
		all.sort((a, b) -> Double.compare(distSq(a.pos(), px, py, pz), distSq(b.pos(), px, py, pz)));
		int max = maxShown.getInt();
		List<Shown> shown = new ArrayList<>(Math.min(max, all.size()));
		for (int i = 0; i < all.size() && i < max; i++) {
			Hit h = all.get(i);
			shown.add(new Shown(new AABB(h.pos()), colorOf(h)));
		}
		visible = shown;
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
			if (fill) {
				r.fillBox(s.box(), (fa << 24) | s.rgb(), true);
			}
			if (outline) {
				r.outlineBox(s.box(), (oa << 24) | s.rgb(), width, true);
			}
		}
		// visible ist nach Entfernung sortiert
		for (int i = 0; i < visible.size() && i < tracerCount.getInt(); i++) {
			r.tracer(visible.get(i).box().getCenter(), visible.get(i).rgb());
		}
	}
}
