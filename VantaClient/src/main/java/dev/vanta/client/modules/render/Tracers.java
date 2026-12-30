package dev.vanta.client.modules.render;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonObject;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.phys.Vec3;

import dev.vanta.client.gui.LabelText;
import dev.vanta.client.gui.QuadBatch;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.modules.client.Performance;
import dev.vanta.client.modules.combat.AntiBot;
import dev.vanta.client.render.Projection;
import dev.vanta.client.render.Render3D;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.ColorSetting;
import dev.vanta.client.setting.ModeSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.util.BlockEntityCache;
import dev.vanta.client.util.ProvenStorage;

/**
 * Dünne Linien zu Spielern, Mobs, Items, Lager-Blöcken und Spawnern, durch Wände sichtbar.
 *
 * Gezeichnet wird zu allem, was der Client kennt, auch wenn Minecraft es gerade nicht darstellt (Entity-Sichtweite).
 * Wie weit der Server Spieler und Mobs überhaupt meldet, bestimmt er selbst.
 */
public class Tracers extends Module {
	private static final double UNLIMITED = 520;

	/** Eine Art von Zielen mit eigenem Schalter, eigener Farbe und eigener Reichweite. */
	private final class Target {
		final BoolSetting enabled;
		final ColorSetting color;
		final NumberSetting range;

		Target(String name, String description, boolean on, int argb, double distance) {
			enabled = add(new BoolSetting(name, description, on));
			color = add(new ColorSetting(name + " Farbe", "Farbe der Linien. Der unterste Regler ist die Deckkraft.", argb))
				.visibleWhen(enabled::isOn);
			range = add(new NumberSetting(name + " Reichweite", "Maximale Entfernung. Unbegrenzt = alles, was geladen ist.",
				distance, 16, UNLIMITED, 8).suffix("m").named(UNLIMITED, "Unbegrenzt")).visibleWhen(enabled::isOn);
		}

		/** Früher galten Farbe und Reichweite für alle Arten gemeinsam. */
		Target formerlyShared() {
			color.formerly("Farbe");
			range.formerly("Reichweite");
			return this;
		}

		double maxSq() {
			double r = range.get();
			return r >= UNLIMITED ? Double.MAX_VALUE : r * r;
		}
	}

	private final Target players = new Target("Spieler", "Andere Spieler anzeigen.", true, 0xB4FFFFFF, UNLIMITED)
		.formerlyShared();
	private final Target monsters = new Target("Monster", "Feindliche Mobs anzeigen.", false, 0xB4FF5252, UNLIMITED)
		.formerlyShared();
	private final Target animals = new Target("Tiere", "Friedliche Mobs: Tiere, Dorfbewohner, Golems.", false, 0xB466BB6A,
		UNLIMITED).formerlyShared();
	private final Target items = new Target("Items", "Herumliegende Items anzeigen.", false, 0xB4FFEB3B, 64);
	private final Target storage = new Target("Lager-Blöcke", "Kisten, Fässer, Shulker, Trichter, Öfen und Loren damit.",
		false, 0xB4D4A15A, 64);
	private final Target spawners = new Target("Spawner", "Spawner und Trial-Spawner anzeigen.", false, 0xB4FF1744, 128);

	public final BoolSetting hideFakes = add(new BoolSetting("Falsche Kisten ausblenden",
		"Manche Server täuschen Kisten und ganze Basen vor. An: Kopierte Basen und eingemauerte Funde ohne freien Raum daneben werden nicht gezeigt, auch vergrabene Schatzkisten.", true))
		.visibleWhen(() -> storage.enabled.isOn() || spawners.enabled.isOn());
	public final BoolSetting onlyProven = add(new BoolSetting("Unterirdisch nur geprüfte",
		"Täuscht der Server unter der Erde Basen vor, erscheinen Kisten und Spawner dort erst, wenn du nah dran warst und sie noch da sind. Auf anderen Servern ändert sich nichts.", true))
		.visibleWhen(() -> storage.enabled.isOn() || spawners.enabled.isOn());
	public final ModeSetting colorMode = add(new ModeSetting("Farbmodus",
		"Fest: jede Art in ihrer Farbe. Entfernung: nah rot, fern grün. Akzent: Client-Farbe.", "Fest", "Fest",
		"Entfernung", "Akzent"));
	public final BoolSetting distanceText = add(new BoolSetting("Entfernung als Text",
		"Schreibt an das Ende jeder Linie, wie weit es bis dorthin ist.", false));
	public final NumberSetting width = add(
		new NumberSetting("Linienstärke", "Breite der Linien in Pixeln.", 1.0, 0.5, 5.0, 0.5).suffix("px"));
	public final ModeSetting start = add(
		new ModeSetting("Startpunkt", "Wo die Linien beginnen.", "Fadenkreuz", "Fadenkreuz", "Füße"));
	public final ModeSetting target = add(new ModeSetting("Ziel", "Wohin die Linie zeigt.", "Körper", "Füße", "Körper", "Kopf"));

	/** Mitten der gefundenen Blöcke, neu nur, wenn sich der Cache geändert hat. */
	private final List<Vec3> storageBlocks = new ArrayList<>();
	private final List<Vec3> spawnerBlocks = new ArrayList<>();
	private boolean hidFakes;
	private boolean hidUnproven;
	private int cacheVersion = -1;
	private int timer;

	/** Schilder werden von Bild zu Bild wiederverwendet. */
	private final List<LabelText> labels = new ArrayList<>();

	public Tracers() {
		super("Tracers", "Dünne Linien zu Spielern, Mobs, Items und Kisten, auch durch Wände.", Category.RENDER);
	}

	/** 512 war früher das Maximum und hieß damit "alles". */
	@Override
	public void migrate(JsonObject settings) {
		for (Target t : new Target[] {players, monsters, animals}) {
			if (!settings.has(t.range.getName()) && t.range.get() >= 512) {
				t.range.set(UNLIMITED);
			}
		}
	}

	@Override
	protected void onDisable() {
		releaseBlocks();
	}

	private void releaseBlocks() {
		BlockEntityCache.release(this);
		storageBlocks.clear();
		spawnerBlocks.clear();
		cacheVersion = -1;
	}

	@Override
	public void onTick() {
		if (!storage.enabled.isOn() && !spawners.enabled.isOn()) {
			if (cacheVersion != -1) {
				releaseBlocks();
			}
			return;
		}
		BlockEntityCache.tick(this);
		if (hidFakes != hideFakes.isOn() || hidUnproven != onlyProven.isOn()) {
			hidFakes = hideFakes.isOn();
			hidUnproven = onlyProven.isOn();
			cacheVersion = -1;
		}
		if (--timer > 0 && cacheVersion != -1 || cacheVersion == BlockEntityCache.version()) {
			return;
		}
		timer = Performance.searchTicks();
		cacheVersion = BlockEntityCache.version();
		storageBlocks.clear();
		spawnerBlocks.clear();
		for (List<BlockEntity> chunk : BlockEntityCache.chunks().values()) {
			for (BlockEntity be : chunk) {
				if (hidFakes && BlockEntityCache.isFake(be) || hidUnproven && ProvenStorage.isUnproven(be.getBlockPos())) {
					continue;
				}
				if (StorageESP.isStorage(be)) {
					storageBlocks.add(Vec3.atCenterOf(be.getBlockPos()));
				} else if (be instanceof SpawnerBlockEntity || be instanceof TrialSpawnerBlockEntity) {
					spawnerBlocks.add(Vec3.atCenterOf(be.getBlockPos()));
				}
			}
		}
	}

	/** Zu welcher Art gehört das Wesen? null = keine Linie. */
	private Target targetOf(Entity e) {
		if (e == mc.player || e.isRemoved()) {
			return null;
		}
		Target t = switch (e) {
			case Player player -> players;
			case ItemEntity item -> items;
			case AbstractMinecartContainer cart -> storage;
			case Enemy enemy -> monsters;
			case Mob mob -> animals;
			default -> null;
		};
		if (t == null || !t.enabled.isOn() || !e.isAlive() || e instanceof Player player && AntiBot.isBot(player)) {
			return null;
		}
		return t;
	}

	private Vec3 pointOn(Entity e, float partialTicks) {
		double height = e.getBbHeight();
		return e.getPosition(partialTicks).add(0, switch (target.get()) {
			case "Füße" -> 0;
			case "Kopf" -> height * 0.9;
			default -> height * 0.5;
		}, 0);
	}

	private int colorOf(Target t, double distSq) {
		int rgb = switch (colorMode.get()) {
			case "Fest" -> t.color.getRgb();
			case "Akzent" -> Theme.accent() & 0xFFFFFF;
			default -> Theme.mix(0xFFFF3B3B, 0xFF3BFF6A, (float) Math.clamp(Math.sqrt(distSq) / 48.0, 0, 1)) & 0xFFFFFF;
		};
		return t.color.getAlpha() << 24 | rgb;
	}

	/** Bekommt jedes Ziel, zu dem eine Linie gehört. */
	private interface Visitor {
		void visit(Vec3 point, int argb, double distSq);
	}

	private void forEachTarget(float partialTicks, Visitor visitor) {
		Vec3 self = mc.player.getPosition(partialTicks);
		for (Entity e : mc.level.entitiesForRendering()) {
			Target t = targetOf(e);
			if (t != null) {
				double distSq = e.distanceToSqr(mc.player);
				if (distSq <= t.maxSq()) {
					visitor.visit(pointOn(e, partialTicks), colorOf(t, distSq), distSq);
				}
			}
		}
		forEachBlock(storage, storageBlocks, self, visitor);
		forEachBlock(spawners, spawnerBlocks, self, visitor);
	}

	private void forEachBlock(Target t, List<Vec3> blocks, Vec3 self, Visitor visitor) {
		if (!t.enabled.isOn()) {
			return;
		}
		double max = t.maxSq();
		for (Vec3 block : blocks) {
			double distSq = block.distanceToSqr(self);
			if (distSq <= max) {
				visitor.visit(block, colorOf(t, distSq), distSq);
			}
		}
	}

	@Override
	public void onRender3D(Render3D r) {
		if (!inGame()) {
			return;
		}
		boolean fromFeet = start.is("Füße");
		// In der Ego-Sicht liegen die Füße genau unter der Kamera, dort beginnen die Linien am unteren Bildschirmrand
		Vec3 feet = fromFeet && !mc.options.getCameraType().isFirstPerson() ? mc.player.getPosition(r.partialTicks()) : null;
		float w = width.getFloat();
		forEachTarget(r.partialTicks(), (point, argb, distSq) -> {
			if (feet != null) {
				r.line(feet, point, argb, w, true);
			} else if (fromFeet) {
				r.tracerFromBottom(point, argb, w);
			} else {
				r.tracer(point, argb, w);
			}
		});
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (!inGame() || !distanceText.isOn()) {
			return;
		}
		Projection.Projector projector = Projection.create(g.guiWidth(), g.guiHeight());
		QuadBatch batch = QuadBatch.begin();
		int max = Performance.maxLabels();
		int[] used = {0};
		forEachTarget(partialTicks, (point, argb, distSq) -> {
			if (used[0] >= max) {
				return;
			}
			double[] s = projector.project(point.x, point.y, point.z);
			if (s == null || !projector.isOnScreen(s, 20)) {
				return;
			}
			if (labels.size() == used[0]) {
				labels.add(new LabelText());
			}
			batch.label(labels.get(used[0]++).distance(Math.sqrt(distSq)), (float) s[0], (float) s[1], 0.8f,
				argb & 0xFFFFFF);
		});
		batch.end(g);
	}
}
