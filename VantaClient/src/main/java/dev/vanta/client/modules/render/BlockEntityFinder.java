package dev.vanta.client.modules.render;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import dev.vanta.client.gui.LabelText;
import dev.vanta.client.gui.QuadBatch;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.module.ModuleRunner;
import dev.vanta.client.modules.client.Performance;
import dev.vanta.client.render.Projection;
import dev.vanta.client.render.Render3D;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ColorSetting;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.setting.Setting;
import dev.vanta.client.util.BlockEntityCache;
import dev.vanta.client.util.ProvenStorage;

/**
 * Markiert Blöcke mit eigenen Daten (Kisten, Spawner usw.) in allen geladenen Chunks. Welche das sind, bestimmen die
 * Unterklassen StorageESP und SpawnerFinder.
 *
 * Die Blöcke kommen aus dem gemeinsamen {@link BlockEntityCache}. Die Funde bleiben in einer Liste, beim Zeichnen wird
 * nichts mehr gesucht. Gezeichnet wird immer durch Wände.
 */
public abstract class BlockEntityFinder extends Module {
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
	public final BoolSetting tracers = add(new BoolSetting("Tracer", "Linien zu jedem markierten Block.", false));
	public final BoolSetting names;
	public final NumberSetting nameScale;
	public final NumberSetting range = add(new NumberSetting("Reichweite",
		"Größte Entfernung zur Seite. Wie tief oder hoch ein Block liegt, zählt hier nicht mit.", 0, 0, 512, 16)
		.suffix("m").named(0, "Unbegrenzt"));
	public final NumberSetting depth = add(new NumberSetting("Tiefe",
		"So viele Blöcke unter dir wird noch gesucht. Ganze Welt = bis zum tiefsten Block.", 0, 0, 384, 8)
		.suffix("m").named(0, "Ganze Welt"));
	public final NumberSetting height = add(new NumberSetting("Höhe",
		"So viele Blöcke über dir wird noch gesucht. Ganze Welt = bis zum höchsten Block.", 0, 0, 384, 8)
		.suffix("m").named(0, "Ganze Welt"));

	public final BoolSetting hideFakes = add(new BoolSetting("Falsche Kisten ausblenden",
		"Manche Server täuschen Kisten und ganze Basen vor. An: Kopierte Basen und eingemauerte Funde ohne freien Raum daneben werden nicht gezeigt, auch vergrabene Schatzkisten.", true));

	public final BoolSetting onlyProven = add(new BoolSetting("Unterirdisch nur geprüfte",
		"Täuscht der Server unter der Erde Basen vor, erscheinen Kisten und Spawner dort erst, wenn du nah dran warst und sie noch da sind. Auf anderen Servern ändert sich nichts.", true));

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

	/** Funde eines Chunks. source ist die Liste aus dem Cache, aus der sie entstanden sind. */
	private record Group(List<BlockEntity> source, List<Hit> hits) {
	}

	/** Eine Lore, ihre Box bewegt sich mit. */
	private record Cart(Entity entity, Entry entry, LabelText label) {
	}

	private final Map<Long, Group> groups = new HashMap<>();
	/** Alles, was gezeigt wird, das nächste zuerst. */
	private List<Hit> shown = List.of();
	private List<Cart> carts = List.of();
	private Object level;
	private int timer;
	private int cacheVersion;
	private int settingsVersion;
	private int modulesVersion;
	private int provenVersion;
	private Vec3 sortedAt = Vec3.ZERO;

	protected BlockEntityFinder(String name, String description, boolean showNames) {
		super(name, description, Category.RENDER);
		names = add(new BoolSetting("Namen", "Name und Entfernung über den Boxen anzeigen.", showNames));
		nameScale = add(new NumberSetting("Namen-Größe", "Größe der Schilder.", 0.8, 0.4, 2.0, 0.1).suffix("x")).visibleWhen(names::isOn);
	}

	/** Zu welcher Art gehört der Block? null = nicht markieren. */
	protected abstract Entry classify(BlockEntity blockEntity);

	/** Für Wesen, die auch dazugehören (Loren mit Kiste). null = nicht markieren. */
	protected Entry classify(Entity entity) {
		return null;
	}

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
		BlockEntityCache.release(this);
		clear();
		level = null;
	}

	private void clear() {
		groups.clear();
		shown = List.of();
		carts = List.of();
	}

	@Override
	public void onTick() {
		BlockEntityCache.tick(this);
		if (!inGame()) {
			clear();
			level = null;
			return;
		}
		if (level != mc.level) {
			level = mc.level;
			clear();
			cacheVersion = BlockEntityCache.version() - 1;
			timer = 0;
		}
		if (--timer > 0) {
			return;
		}
		timer = Performance.searchTicks();
		findCarts();
		boolean changed = false;
		if (settingsVersion != Setting.version() || modulesVersion != ModuleRunner.version()) {
			// Farben, Arten oder Reichweite können anders sein. Die Chunks müssen dafür nicht neu gelesen werden
			settingsVersion = Setting.version();
			modulesVersion = ModuleRunner.version();
			groups.clear();
			changed = true;
		}
		if (provenVersion != ProvenStorage.version()) {
			// Geprüfte Kisten gelten nicht mehr als falsch, dafür liest der Cache den Chunk nicht neu
			provenVersion = ProvenStorage.version();
			groups.clear();
			changed = true;
		}
		if (changed || cacheVersion != BlockEntityCache.version()) {
			cacheVersion = BlockEntityCache.version();
			updateGroups();
			changed = true;
		}
		Vec3 eye = mc.player.getEyePosition();
		if (changed || eye.distanceToSqr(sortedAt) > 1) {
			sortedAt = eye;
			rebuildShown(eye);
		}
	}

	/** Nur Chunks, die der Cache neu gelesen hat, werden neu ausgewertet. */
	private void updateGroups() {
		var chunks = BlockEntityCache.chunks();
		groups.keySet().removeIf(key -> !chunks.containsKey(key.longValue()));
		for (var chunk : chunks.long2ObjectEntrySet()) {
			Group group = groups.get(chunk.getLongKey());
			if (group == null || group.source() != chunk.getValue()) {
				groups.put(chunk.getLongKey(), new Group(chunk.getValue(), hitsOf(chunk.getValue())));
			}
		}
	}

	private List<Hit> hitsOf(List<BlockEntity> source) {
		List<Hit> hits = new ArrayList<>();
		for (BlockEntity be : source) {
			if (hideFakes.isOn() && BlockEntityCache.isFake(be)) {
				continue;
			}
			Entry entry = classify(be);
			AABB box = entry == null || !entry.enabled.isOn() ? null : boxFor(be);
			if (box != null) {
				hits.add(new Hit(be.getBlockPos().immutable(), box, colorFor(be, entry), entry, nameOf(be)));
			}
		}
		return hits.isEmpty() ? List.of() : hits;
	}

	private void findCarts() {
		List<Cart> list = new ArrayList<>();
		for (Entity entity : mc.level.entitiesForRendering()) {
			Entry entry = classify(entity);
			if (entry != null && entry.enabled.isOn() && inRange(entity.blockPosition())) {
				list.add(new Cart(entity, entry, new LabelText(entity.getType().getDescription().getString())));
			}
		}
		carts = list.isEmpty() ? List.of() : list;
	}

	private void rebuildShown(Vec3 eye) {
		List<Hit> list = new ArrayList<>();
		for (Group group : groups.values()) {
			for (Hit hit : group.hits()) {
				if (inRange(hit.pos) && !(onlyProven.isOn() && ProvenStorage.isUnproven(hit.pos))) {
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
		boolean lines = tracers.isOn();
		for (Hit hit : shown) {
			r.box(hit.box, fill == 0 ? 0 : fill | hit.rgb, outline == 0 ? 0 : outline | hit.rgb, width, true);
			if (lines) {
				r.tracer(hit.center, hit.rgb);
			}
		}
		for (Cart cart : carts) {
			if (cart.entity().isRemoved()) {
				continue;
			}
			int rgb = cart.entry().color.getRgb();
			AABB box = cart.entity().getBoundingBox()
				.move(cart.entity().getPosition(r.partialTicks()).subtract(cart.entity().position()));
			r.box(box, fill == 0 ? 0 : fill | rgb, outline == 0 ? 0 : outline | rgb, width, true);
			if (lines) {
				r.tracer(box.getCenter(), rgb);
			}
		}
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!inGame() || !names.isOn() || shown.isEmpty() && carts.isEmpty()) {
			return;
		}
		Vec3 eye = mc.player.getEyePosition();
		Projection.Projector projector = Projection.create(g.guiWidth(), g.guiHeight());
		QuadBatch batch = QuadBatch.begin();
		float scale = nameScale.getFloat();
		for (Cart cart : carts) {
			Vec3 at = cart.entity().getPosition(partialTicks);
			double[] s = projector.project(at.x, at.y + cart.entity().getBbHeight() + 0.2, at.z);
			if (s != null && projector.isOnScreen(s, 80)) {
				batch.label(cart.label().distance(at.distanceTo(eye)), (float) s[0], (float) s[1], scale,
					cart.entry().color.getRgb());
			}
		}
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
