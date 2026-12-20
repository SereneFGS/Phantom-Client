package dev.phantom.client.modules.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import dev.phantom.client.gui.LabelText;
import dev.phantom.client.gui.QuadBatch;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.module.ModuleRunner;
import dev.phantom.client.modules.client.Performance;
import dev.phantom.client.render.Projection;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ColorSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.setting.Setting;
import dev.phantom.client.util.ChunkWatcher;

/**
 * Markiert Blöcke mit eigenen Daten (Kisten, Spawner usw.) in allen geladenen Chunks. Welche das sind, bestimmen die
 * Unterklassen StorageESP und SpawnerFinder.
 *
 * Ein Chunk wird nur gelesen, wenn er neu ist oder sich darin ein solcher Block geändert hat. Die Funde bleiben in einer
 * Liste, beim Zeichnen wird nichts mehr gesucht.
 */
public abstract class BlockEntityFinder extends Module {
	/** Damit nach einem Weltwechsel nicht alle Chunks in einem Tick drankommen. */
	private static final int CHUNKS_PER_TICK = 48;

	public final ModeSetting mode = add(
		new ModeSetting("Modus", "Wie die Blöcke markiert werden.", "Beides", "Umriss", "Füllung", "Beides"));
	public final NumberSetting outlineAlpha = add(
		new NumberSetting("Umriss-Deckkraft", "Deckkraft der Linien.", 255, 20, 255, 5))
		.visibleWhen(() -> !mode.is("Füllung"));
	public final NumberSetting fillAlpha = add(
		new NumberSetting("Füllungs-Deckkraft", "Deckkraft der Füllung.", 45, 5, 255, 5))
		.visibleWhen(() -> !mode.is("Umriss"));
	public final NumberSetting lineWidth = add(new NumberSetting("Linienbreite", "Dicke der Linien.", 2.0, 1.0, 6.0, 0.5))
		.visibleWhen(() -> !mode.is("Füllung"));
	public final BoolSetting throughWalls = add(new BoolSetting("Durch Wände", "Auch hinter Blöcken anzeigen.", true));
	public final BoolSetting tracers = add(new BoolSetting("Tracer", "Linien zu jedem markierten Block.", false));
	public final BoolSetting names;
	public final NumberSetting nameScale;
	public final NumberSetting range = add(new NumberSetting("Reichweite",
		"Maximale waagerechte Entfernung (0 = alle geladenen Chunks).", 0, 0, 512, 16).suffix("m"));
	public final NumberSetting depth = add(new NumberSetting("Tiefe",
		"So viele Blöcke unter dir wird noch gesucht (0 = bis ganz nach unten).", 0, 0, 384, 8).suffix("m"));
	public final NumberSetting height = add(new NumberSetting("Höhe",
		"So viele Blöcke über dir wird noch gesucht (0 = bis ganz nach oben).", 0, 0, 384, 8).suffix("m"));

	/** Eine Block-Art mit eigenem Schalter und eigener Farbe. */
	protected final class Entry {
		final BoolSetting enabled;
		final ColorSetting color;

		Entry(String name, int argb, boolean on) {
			enabled = add(new BoolSetting(name, name + " markieren.", on));
			color = add(new ColorSetting(name + " Farbe", "Farbe der Markierung.", argb)).visibleWhen(enabled::isOn);
		}
	}

	private static final class Hit {
		final BlockPos pos;
		final AABB box;
		final Vec3 center;
		final int rgb;
		final Entry entry;
		final LabelText label;
		double distance;

		Hit(BlockPos pos, AABB box, int rgb, Entry entry, String name) {
			this.pos = pos;
			this.box = box;
			this.center = box.getCenter();
			this.rgb = rgb;
			this.entry = entry;
			this.label = new LabelText(name);
		}
	}

	/** Merkt sich geänderte Chunks, gelesen werden sie im nächsten Tick. */
	private final ChunkWatcher.Listener watcher = new ChunkWatcher.Listener() {
		@Override
		public void chunkLoaded(int x, int z) {
			dirty.add(ChunkPos.pack(x, z));
		}

		@Override
		public void chunkUnloaded(int x, int z) {
			dirty.remove(ChunkPos.pack(x, z));
			if (found.remove(ChunkPos.pack(x, z)) != null) {
				changed = true;
			}
		}

		@Override
		public void blockChanged(BlockPos pos, BlockState before, BlockState after) {
			if (before != after && (before.hasBlockEntity() || after.hasBlockEntity())) {
				chunkLoaded(pos.getX() >> 4, pos.getZ() >> 4);
			}
		}

		@Override
		public void blockDataChanged(BlockPos pos) {
			chunkLoaded(pos.getX() >> 4, pos.getZ() >> 4);
		}
	};

	private final Map<Long, List<Hit>> found = new HashMap<>();
	private final Set<Long> dirty = new HashSet<>();
	/** Alles, was gezeigt wird, das nächste zuerst. */
	private List<Hit> shown = List.of();
	private boolean changed;
	private Object level;
	private int timer;
	private int settingsVersion;
	private int modulesVersion;
	private Vec3 sortedAt = Vec3.ZERO;

	protected BlockEntityFinder(String name, String description, boolean showNames) {
		super(name, description, Category.RENDER);
		names = add(new BoolSetting("Namen", "Name und Entfernung über den Boxen anzeigen.", showNames));
		nameScale = add(new NumberSetting("Namen-Größe", "Größe der Schilder.", 0.8, 0.4, 2.0, 0.1).suffix("x")).visibleWhen(names::isOn);
	}

	/** Zu welcher Art gehört der Block? null = nicht markieren. */
	protected abstract Entry classify(BlockEntity blockEntity);

	protected int colorFor(BlockEntity blockEntity, Entry entry) {
		return entry.color.getRgb();
	}

	protected String nameOf(BlockEntity blockEntity) {
		return blockEntity.getBlockState().getBlock().getName().getString();
	}

	/** Für jeden gezeigten Block, jedes Mal wenn sich die Liste ändert. */
	protected void onFound(BlockPos pos, String name, Entry entry) {
	}

	@Override
	protected void onDisable() {
		ChunkWatcher.remove(watcher);
		clear();
		level = null;
	}

	private void clear() {
		found.clear();
		dirty.clear();
		shown = List.of();
	}

	/** Alle geladenen Chunks neu lesen. */
	private void readAll() {
		clear();
		int radius = Math.max(2, mc.options.getEffectiveRenderDistance()) + 1;
		ChunkPos center = mc.player.chunkPosition();
		for (int x = center.x() - radius; x <= center.x() + radius; x++) {
			for (int z = center.z() - radius; z <= center.z() + radius; z++) {
				if (mc.level.getChunkSource().hasChunk(x, z)) {
					dirty.add(ChunkPos.pack(x, z));
				}
			}
		}
		changed = true;
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			clear();
			level = null;
			return;
		}
		ChunkWatcher.add(watcher);
		if (level != mc.level) {
			level = mc.level;
			settingsVersion = Setting.version();
			modulesVersion = ModuleRunner.version();
			timer = 0;
			readAll();
		}
		Iterator<Long> it = dirty.iterator();
		for (int i = 0; i < CHUNKS_PER_TICK && it.hasNext(); i++) {
			read(it.next());
			it.remove();
		}
		if (--timer > 0) {
			return;
		}
		timer = Performance.searchTicks();
		if (settingsVersion != Setting.version() || modulesVersion != ModuleRunner.version()) {
			// Farben, Arten oder Reichweite können anders sein, gilt ab der nächsten Runde
			settingsVersion = Setting.version();
			modulesVersion = ModuleRunner.version();
			List<Hit> visible = shown;
			readAll();
			shown = visible; // bis dahin nicht flackern
			timer = 1;
			return;
		}
		// Beim Teleportieren meldet Minecraft die alten Chunks nicht ab
		if (found.keySet().removeIf(key -> !mc.level.getChunkSource().hasChunk(ChunkPos.getX(key), ChunkPos.getZ(key)))) {
			changed = true;
		}
		Vec3 eye = mc.player.getEyePosition();
		if (dirty.isEmpty() && (changed || eye.distanceToSqr(sortedAt) > 1)) {
			changed = false;
			sortedAt = eye;
			rebuildShown(eye);
		}
	}

	private void read(long key) {
		List<Hit> hits = new ArrayList<>();
		int x = ChunkPos.getX(key);
		int z = ChunkPos.getZ(key);
		if (mc.level.getChunkSource().hasChunk(x, z)) {
			for (BlockEntity be : mc.level.getChunk(x, z).getBlockEntities().values()) {
				Entry entry = classify(be);
				AABB box = entry == null || !entry.enabled.isOn() ? null : boxFor(be);
				if (box != null) {
					hits.add(new Hit(be.getBlockPos().immutable(), box, colorFor(be, entry), entry, nameOf(be)));
				}
			}
		}
		if (!hits.isEmpty()) {
			found.put(key, hits);
			changed = true;
		} else if (found.remove(key) != null) {
			changed = true;
		}
	}

	private void rebuildShown(Vec3 eye) {
		List<Hit> list = new ArrayList<>();
		for (List<Hit> hits : found.values()) {
			for (Hit hit : hits) {
				if (inRange(hit.pos)) {
					hit.distance = hit.center.distanceToSqr(eye);
					list.add(hit);
				}
			}
		}
		list.sort(Comparator.comparingDouble(hit -> hit.distance));
		shown = list;
		for (Hit hit : list) {
			onFound(hit.pos, hit.label.name(), hit.entry);
		}
	}

	private boolean inRange(BlockPos pos) {
		double dx = pos.getX() + 0.5 - mc.player.getX();
		double dz = pos.getZ() + 0.5 - mc.player.getZ();
		double dy = pos.getY() - mc.player.getY();
		return (range.get() <= 0 || dx * dx + dz * dz <= range.get() * range.get())
			&& (depth.get() <= 0 || dy >= -depth.get()) && (height.get() <= 0 || dy <= height.get());
	}

	private AABB boxFor(BlockEntity be) {
		BlockPos pos = be.getBlockPos();
		BlockState state = be.getBlockState();
		if (be instanceof ChestBlockEntity && state.hasProperty(ChestBlock.TYPE)) {
			ChestType type = state.getValue(ChestBlock.TYPE);
			if (type == ChestType.LEFT) {
				// Die zweite Hälfte einer Doppelkiste wird von der rechten Hälfte mitgezeichnet.
				return null;
			}
			AABB box = shapeBox(pos, state);
			if (type != ChestType.SINGLE) {
				BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
				box = box.minmax(shapeBox(other, mc.level.getBlockState(other)));
			}
			return box;
		}
		return shapeBox(pos, state);
	}

	private AABB shapeBox(BlockPos pos, BlockState state) {
		VoxelShape shape = state.getShape(mc.level, pos);
		return shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
	}

	@Override
	public void onRender3D(Render3D r) {
		int fill = mode.is("Umriss") ? 0 : fillAlpha.getInt() << 24;
		int outline = mode.is("Füllung") ? 0 : outlineAlpha.getInt() << 24;
		float width = lineWidth.getFloat();
		boolean seeThrough = throughWalls.isOn();
		boolean lines = tracers.isOn();
		for (Hit hit : shown) {
			r.box(hit.box, fill == 0 ? 0 : fill | hit.rgb, outline == 0 ? 0 : outline | hit.rgb, width, seeThrough);
			if (lines) {
				r.tracer(hit.center, hit.rgb);
			}
		}
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!inGame() || !names.isOn() || shown.isEmpty()) {
			return;
		}
		Vec3 eye = mc.player.getEyePosition();
		Projection.Projector projector = Projection.create(g.guiWidth(), g.guiHeight());
		QuadBatch batch = QuadBatch.begin();
		float scale = nameScale.getFloat();
		// Das nächste zuletzt, damit es oben liegt
		for (int i = Math.min(shown.size(), Performance.maxLabels()) - 1; i >= 0; i--) {
			Hit hit = shown.get(i);
			double[] s = projector.project(hit.center.x, hit.box.maxY + 0.2, hit.center.z);
			if (s != null && projector.isOnScreen(s, 80)) {
				batch.label(hit.label.distance(hit.center.distanceTo(eye)), (float) s[0], (float) s[1], scale, hit.rgb);
			}
		}
		batch.end(g);
	}
}
