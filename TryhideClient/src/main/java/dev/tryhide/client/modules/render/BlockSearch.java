package dev.tryhide.client.modules.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;

import dev.tryhide.client.TryhideClient;
import dev.tryhide.client.blocksearch.BlockSearchList;
import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.render.Render3D;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.ColorSetting;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;

/**
 * Sucht bestimmte Blöcke (Spawner, Portale, Shulker usw.) in den geladenen Chunks und markiert sie durch Wände.
 * Eigene Blöcke: /bsuche add <Block>
 */
public class BlockSearch extends Module {
	private final class Entry {
		final BoolSetting enabled;
		final ColorSetting color;
		final Predicate<String> matcher;

		Entry(String name, int rgb, boolean on, Predicate<String> matcher) {
			this.enabled = add(new BoolSetting(name, name + " suchen.", on));
			this.color = add(new ColorSetting(name + " Farbe", "", 0xFF000000 | rgb)).visibleWhen(enabled::isOn);
			this.matcher = matcher;
		}
	}

	private record Hit(BlockPos pos, Entry entry, Block block) {
	}

	private record Shown(AABB box, int rgb) {
	}

	public final ModeSetting mode = add(
		new ModeSetting("Modus", "Wie die Blöcke markiert werden.", "Beides", "Umriss", "Füllung", "Beides"));
	public final NumberSetting fillAlpha = add(new NumberSetting("Füllung", "Deckkraft der Füllung.", 50, 5, 255, 5))
		.visibleWhen(() -> !mode.is("Umriss"));
	public final NumberSetting outlineAlpha = add(new NumberSetting("Umriss", "Deckkraft der Linien.", 230, 20, 255, 5))
		.visibleWhen(() -> !mode.is("Füllung"));
	public final NumberSetting lineWidth = add(new NumberSetting("Linienbreite", "Dicke der Linien.", 2.0, 1.0, 6.0, 0.5))
		.visibleWhen(() -> !mode.is("Füllung"));
	public final BoolSetting tracers = add(new BoolSetting("Tracer", "Linien vom Fadenkreuz zu jedem Fund.", false));
	public final BoolSetting realShulkerColor = add(new BoolSetting("Shulker-Echtfarbe",
		"Shulkerkisten in ihrer eingefärbten Farbe.", true));
	public final NumberSetting chunkRange = add(
		new NumberSetting("Reichweite", "Suchradius in Chunks.", 6, 1, 16, 1).suffix(" Chunks"));
	public final NumberSetting maxShown = add(new NumberSetting("Max. Anzahl",
		"Höchstens so viele Blöcke gleichzeitig zeigen (nächste zuerst).", 1000, 50, 5000, 50));

	private final List<Entry> entries = new ArrayList<>();
	private final Entry shulkers;
	private final Entry custom;

	private static final Object NONE = new Object();
	private final Map<Block, Object> blockCache = new ConcurrentHashMap<>();
	private int cacheVersion = -1;

	private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Tryhide-BlockSearch");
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
		entry("Spawner", 0xFF1744, true, p -> p.equals("spawner"));
		entry("Trial-Spawner", 0xFF9100, true, p -> p.equals("trial_spawner"));
		entry("Tresore", 0xFFD54F, false, p -> p.equals("vault"));
		entry("Endportal-Rahmen", 0x66BB6A, true, p -> p.equals("end_portal_frame"));
		entry("Endportal", 0x26C6DA, true, p -> p.equals("end_portal") || p.equals("end_gateway"));
		entry("Netherportal", 0xB388FF, false, p -> p.equals("nether_portal"));
		shulkers = entry("Shulkerkisten", 0xAB47BC, true, p -> p.endsWith("shulker_box"));
		entry("Betten", 0xEF5350, false, p -> p.endsWith("_bed"));
		entry("Leuchtfeuer", 0x80DEEA, true, p -> p.equals("beacon"));
		entry("Ambosse", 0x9E9E9E, false, p -> p.endsWith("anvil"));
		entry("Verzauberungstisch", 0x7C4DFF, false, p -> p.equals("enchanting_table"));
		entry("Knospender Amethyst", 0xCE93D8, false, p -> p.equals("budding_amethyst"));
		entry("Drachenei", 0x8E24AA, true, p -> p.equals("dragon_egg"));
		custom = entry("Eigene Blöcke", 0xFFFFFF, true, p -> false);
	}

	private Entry entry(String name, int rgb, boolean on, Predicate<String> matcher) {
		Entry e = new Entry(name, rgb, on, matcher);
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
						TryhideClient.LOGGER.debug("Block-Suche fehlgeschlagen", e);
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
							hits.add(new Hit(new BlockPos(baseX + x, minY + i * 16 + y, baseZ + z), e, state.getBlock()));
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
				if (h.entry().enabled.isOn()) {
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
			if (tracers.isOn()) {
				r.tracer(s.box().getCenter(), (oa << 24) | s.rgb(), 1.5f);
			}
		}
	}
}
