package dev.phantom.client.modules.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import dev.phantom.client.gui.Draw;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.render.Projection;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ColorSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Markiert Blöcke mit eigenen Daten (Kisten, Spawner usw.) in allen geladenen Chunks. Welche das sind, bestimmen die
 * Unterklassen StorageESP und SpawnerFinder.
 */
public abstract class BlockEntityFinder extends Module {
	/** Mehr Schilder auf einmal sind unlesbar, es bleiben die nächsten. */
	private static final int MAX_LABELS = 80;
	private static final int SCAN_TICKS = 10;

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
			color = add(new ColorSetting(name + " Farbe", "", argb)).visibleWhen(enabled::isOn);
		}
	}

	private record Hit(AABB box, int rgb, String name) {
	}

	private List<Hit> cache = List.of();
	private int timer;

	protected BlockEntityFinder(String name, String description, boolean showNames) {
		super(name, description, Category.RENDER);
		names = add(new BoolSetting("Namen", "Name und Entfernung über den Boxen anzeigen.", showNames));
		nameScale = add(new NumberSetting("Namen-Größe", "", 0.8, 0.4, 2.0, 0.1).suffix("x")).visibleWhen(names::isOn);
	}

	/** Zu welcher Art gehört der Block? null = nicht markieren. */
	protected abstract Entry classify(BlockEntity blockEntity);

	protected int colorFor(BlockEntity blockEntity, Entry entry) {
		return entry.color.getRgb();
	}

	protected String nameOf(BlockEntity blockEntity) {
		return blockEntity.getBlockState().getBlock().getName().getString();
	}

	/** Für jeden Block, der bei einer Suche gefunden wurde. */
	protected void onFound(BlockEntity blockEntity, Entry entry) {
	}

	@Override
	protected void onEnable() {
		timer = 0;
	}

	@Override
	protected void onDisable() {
		cache = List.of();
	}

	@Override
	public String getSuffix() {
		return Integer.toString(cache.size());
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			cache = List.of();
			return;
		}
		if (timer-- <= 0) {
			timer = SCAN_TICKS;
			scan();
		}
	}

	private void scan() {
		List<Hit> hits = new ArrayList<>();
		int radius = Math.max(2, mc.options.getEffectiveRenderDistance()) + 1;
		ChunkPos.rangeClosed(mc.player.chunkPosition(), radius)
			.filter(c -> mc.level.hasChunk(c.x(), c.z()))
			.map(c -> mc.level.getChunk(c.x(), c.z()))
			.filter(Objects::nonNull)
			.forEach((LevelChunk chunk) -> {
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					Entry entry = classify(be);
					if (entry == null || !entry.enabled.isOn() || !inRange(be.getBlockPos())) {
						continue;
					}
					AABB box = boxFor(be);
					if (box != null) {
						hits.add(new Hit(box, colorFor(be, entry), nameOf(be)));
						onFound(be, entry);
					}
				}
			});
		cache = hits;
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
		boolean outline = !mode.is("Füllung");
		boolean fill = !mode.is("Umriss");
		boolean seeThrough = throughWalls.isOn();
		for (Hit hit : cache) {
			if (fill) {
				r.fillBox(hit.box(), (fillAlpha.getInt() << 24) | hit.rgb(), seeThrough);
			}
			if (outline) {
				r.outlineBox(hit.box(), (outlineAlpha.getInt() << 24) | hit.rgb(), lineWidth.getFloat(), seeThrough);
			}
			if (tracers.isOn()) {
				r.tracer(hit.box().getCenter(), hit.rgb());
			}
		}
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!inGame() || !names.isOn() || cache.isEmpty()) {
			return;
		}
		Vec3 eye = mc.player.getEyePosition();
		List<Hit> nearest = new ArrayList<>(cache);
		nearest.sort(Comparator.comparingDouble(hit -> hit.box().getCenter().distanceToSqr(eye)));
		if (nearest.size() > MAX_LABELS) {
			nearest = nearest.subList(0, MAX_LABELS);
		}
		Projection.Projector projector = Projection.create(g.guiWidth(), g.guiHeight());
		for (Hit hit : nearest.reversed()) { // das nächste zuletzt, damit es oben liegt
			Vec3 center = hit.box().getCenter();
			double[] s = projector.project(center.x, hit.box().maxY + 0.2, center.z);
			if (s != null) {
				Draw.label(g, mc.font, (float) s[0], (float) s[1], nameScale.getFloat(), hit.rgb(), hit.name(),
					Math.round(center.distanceTo(eye)) + "m");
				g.guiRenderState.up();
			}
		}
	}
}
