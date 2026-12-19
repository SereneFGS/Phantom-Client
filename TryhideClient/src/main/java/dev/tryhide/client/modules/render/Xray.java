package dev.tryhide.client.modules.render;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;

import dev.tryhide.client.TryhideClient;
import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.render.Render3D;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;

/**
 * Zeigt Erze durch Wände (Boxen um jeden Erzblock). Sucht im Hintergrund Chunk für Chunk.
 */
public class Xray extends Module {
	private enum Ore {
		DIAMOND("Diamant", 0x4FE3E3, "diamond_ore", "deepslate_diamond_ore"),
		DEBRIS("Antiker Schrott", 0xA0522D, "ancient_debris"),
		EMERALD("Smaragd", 0x2EE05A, "emerald_ore", "deepslate_emerald_ore"),
		GOLD("Gold", 0xFFD700, "gold_ore", "deepslate_gold_ore", "nether_gold_ore"),
		IRON("Eisen", 0xE0B08A, "iron_ore", "deepslate_iron_ore"),
		REDSTONE("Redstone", 0xFF2020, "redstone_ore", "deepslate_redstone_ore"),
		LAPIS("Lapis", 0x2850FF, "lapis_ore", "deepslate_lapis_ore"),
		COPPER("Kupfer", 0xE07840, "copper_ore", "deepslate_copper_ore"),
		COAL("Kohle", 0x303030, "coal_ore", "deepslate_coal_ore"),
		QUARTZ("Quarz", 0xF0EAD6, "nether_quartz_ore");

		final String label;
		final int rgb;
		final String[] ids;

		Ore(String label, int rgb, String... ids) {
			this.label = label;
			this.rgb = rgb;
			this.ids = ids;
		}
	}

	private record Hit(BlockPos pos, Ore ore) {
	}

	private final Map<Ore, BoolSetting> enabledOres = new HashMap<>();

	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Durchsichtig: alle anderen Blöcke verschwinden, nur Erze bleiben. Boxen: Boxen um die Erze. Beides: beides.",
		"Durchsichtig", "Durchsichtig", "Boxen", "Beides"));
	public final BoolSetting extras = add(new BoolSetting("Spawner & Kisten",
		"Im Durchsichtig-Modus auch Spawner, Kisten, Shulker und Fässer zeigen.", true))
		.visibleWhen(() -> !mode.is("Boxen"));
	public final BoolSetting showLava = add(new BoolSetting("Lava zeigen", "Lava bleibt sichtbar.", true))
		.visibleWhen(() -> !mode.is("Boxen"));
	public final NumberSetting chunkRange = add(
		new NumberSetting("Reichweite", "Suchradius in Chunks.", 4, 1, 10, 1).suffix(" Chunks"));
	public final NumberSetting fillAlpha = add(new NumberSetting("Füllung", "Deckkraft der Füllung.", 60, 0, 255, 5))
		.visibleWhen(() -> !mode.is("Durchsichtig"));
	public final NumberSetting outlineAlpha = add(new NumberSetting("Umriss", "Deckkraft der Linien.", 220, 0, 255, 5))
		.visibleWhen(() -> !mode.is("Durchsichtig"));
	public final NumberSetting maxShown = add(
		new NumberSetting("Max. Anzahl", "Höchstens so viele Erze gleichzeitig zeigen (nächste zuerst).", 1500, 100,
			5000, 100));

	private static final Map<Block, Ore> BLOCK_CACHE = new ConcurrentHashMap<>();
	private static final Ore NONE_MARKER = null;
	private static final Set<Block> NOT_ORE = ConcurrentHashMap.newKeySet();

	private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Tryhide-Xray");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	private final Map<Long, List<Hit>> results = new ConcurrentHashMap<>();
	private final Map<Long, Long> scannedAt = new HashMap<>();
	private Future<?> running;
	private Object lastLevel;
	private List<Hit> visible = new ArrayList<>();
	private int sortTimer;

	private static final Map<Block, String> PATHS = new ConcurrentHashMap<>();
	private volatile boolean transparent;
	private String renderedState = "";

	public Xray() {
		super("Xray", "Macht die Welt durchsichtig, sodass nur Erze sichtbar bleiben (oder Boxen um Erze).", Category.RENDER);
		for (Ore ore : Ore.values()) {
			boolean on = ore != Ore.COAL && ore != Ore.COPPER && ore != Ore.QUARTZ;
			enabledOres.put(ore, add(new BoolSetting(ore.label, ore.label + " anzeigen.", on)));
		}
	}

	@Override
	public String getSuffix() {
		return Integer.toString(visible.size());
	}

	@Override
	protected void onEnable() {
		clear();
		transparent = !mode.is("Boxen");
		renderedState = stateKey();
		reloadChunks();
	}

	@Override
	protected void onDisable() {
		clear();
		boolean wasTransparent = transparent;
		transparent = false;
		if (wasTransparent) {
			reloadChunks();
		}
	}

	private void reloadChunks() {
		if (mc.levelRenderer != null && mc.level != null) {
			mc.levelRenderer.allChanged();
		}
	}

	/** Alles, was beim Durchsichtig-Modus das Aussehen der Chunks bestimmt. */
	private String stateKey() {
		StringBuilder sb = new StringBuilder(mode.get()).append(extras.isOn()).append(showLava.isOn());
		for (Ore ore : Ore.values()) {
			sb.append(enabledOres.get(ore).isOn() ? '1' : '0');
		}
		return sb.toString();
	}

	/** Durchsichtig-Modus aktiv (für die Render-Mixins, wird aus Chunk-Threads gelesen). */
	public boolean isTransparent() {
		return transparent;
	}

	private static String pathOf(Block block) {
		return PATHS.computeIfAbsent(block, b -> BuiltInRegistries.BLOCK.getKey(b).getPath());
	}

	/** Bleibt der Block im Durchsichtig-Modus sichtbar? */
	public boolean isVisibleBlock(Block block) {
		Ore ore = oreOf(block);
		if (ore != null) {
			return enabledOres.get(ore).isOn();
		}
		String path = pathOf(block);
		if (showLava.isOn() && path.equals("lava")) {
			return true;
		}
		if (extras.isOn()) {
			return path.equals("spawner") || path.equals("trial_spawner") || path.equals("chest")
				|| path.equals("trapped_chest") || path.equals("ender_chest") || path.equals("barrel")
				|| path.endsWith("shulker_box");
		}
		return false;
	}

	/** null = Vanilla entscheiden lassen, sonst ob die Seite gezeichnet wird. */
	public Boolean shouldDrawSide(BlockState state) {
		if (!transparent || state == null) {
			return null;
		}
		return isVisibleBlock(state.getBlock());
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

	private static Ore oreOf(Block block) {
		Ore cached = BLOCK_CACHE.get(block);
		if (cached != null) {
			return cached;
		}
		if (NOT_ORE.contains(block)) {
			return NONE_MARKER;
		}
		String path = BuiltInRegistries.BLOCK.getKey(block).getPath();
		for (Ore ore : Ore.values()) {
			for (String id : ore.ids) {
				if (id.equals(path)) {
					BLOCK_CACHE.put(block, ore);
					return ore;
				}
			}
		}
		NOT_ORE.add(block);
		return NONE_MARKER;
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

		// Einstellungen geändert? Dann Chunks neu bauen.
		String stateNow = stateKey();
		if (!stateNow.equals(renderedState)) {
			renderedState = stateNow;
			transparent = !mode.is("Boxen");
			reloadChunks();
		}
		if (mode.is("Durchsichtig")) {
			visible = new ArrayList<>();
			return;
		}

		ChunkPos center = mc.player.chunkPosition();
		int r = chunkRange.getInt();

		// Ergebnisse außerhalb der Reichweite verwerfen
		results.keySet().removeIf(key -> {
			int cx = (int) (key & 0xFFFFFFFFL);
			int cz = (int) (key >>> 32);
			return Math.abs(cx - center.x()) > r + 1 || Math.abs(cz - center.z()) > r + 1;
		});
		scannedAt.keySet().removeIf(key -> !results.containsKey(key) && isFar(key, center, r));

		// Nächsten Chunk suchen, der (neu) gescannt werden muss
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
					if (at != null && now - at < 8000) {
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
						TryhideClient.LOGGER.debug("Xray-Scan fehlgeschlagen", e);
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
			if (section == null || section.hasOnlyAir()
				|| !section.maybeHas(state -> oreOf(state.getBlock()) != null)) {
				continue;
			}
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = section.getBlockState(x, y, z);
						Ore ore = oreOf(state.getBlock());
						if (ore != null) {
							hits.add(new Hit(new BlockPos(baseX + x, minY + i * 16 + y, baseZ + z), ore));
						}
					}
				}
			}
		}
		return hits;
	}

	private void rebuildVisible() {
		Set<Ore> wanted = new HashSet<>();
		for (Map.Entry<Ore, BoolSetting> e : enabledOres.entrySet()) {
			if (e.getValue().isOn()) {
				wanted.add(e.getKey());
			}
		}
		List<Hit> all = new ArrayList<>();
		for (List<Hit> list : results.values()) {
			for (Hit h : list) {
				if (wanted.contains(h.ore())) {
					all.add(h);
				}
			}
		}
		double px = mc.player.getX();
		double py = mc.player.getY();
		double pz = mc.player.getZ();
		all.sort((a, b) -> Double.compare(distSq(a.pos(), px, py, pz), distSq(b.pos(), px, py, pz)));
		int max = maxShown.getInt();
		visible = all.size() > max ? new ArrayList<>(all.subList(0, max)) : all;
	}

	private static double distSq(BlockPos pos, double x, double y, double z) {
		double dx = pos.getX() + 0.5 - x;
		double dy = pos.getY() + 0.5 - y;
		double dz = pos.getZ() + 0.5 - z;
		return dx * dx + dy * dy + dz * dz;
	}

	@Override
	public void onRender3D(Render3D r) {
		if (mode.is("Durchsichtig")) {
			return;
		}
		int fa = fillAlpha.getInt();
		int oa = outlineAlpha.getInt();
		for (Hit h : visible) {
			AABB box = new AABB(h.pos());
			if (fa > 0) {
				r.fillBox(box, (fa << 24) | h.ore().rgb, true);
			}
			if (oa > 0) {
				r.outlineBox(box, (oa << 24) | h.ore().rgb, 1.5f, true);
			}
		}
	}
}
