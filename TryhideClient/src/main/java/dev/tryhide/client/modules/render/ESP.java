package dev.tryhide.client.modules.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.gui.Theme;
import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.render.Projection;
import dev.tryhide.client.render.Render3D;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.ColorSetting;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;

public class ESP extends Module {
	private static final int NEAR_COLOR = 0xFFFF3B3B;
	private static final int FAR_COLOR = 0xFF3BFF6A;

	public final ModeSetting mode = add(new ModeSetting("Modus",
		"Glow: Umriss durch Wände. Box: Box um das Ziel. Beides: Glow und Box.", "Beides", "Glow", "Box", "Beides"));
	public final ModeSetting boxStyle = add(
		new ModeSetting("Box-Stil", "3D-Box in der Welt oder flacher 2D-Rahmen auf dem Bildschirm.", "2D", "2D", "3D"))
		.visibleWhen(() -> !mode.is("Glow"));

	// Ziele
	public final BoolSetting players = add(new BoolSetting("Spieler", "Andere Spieler markieren.", true));
	public final ColorSetting playerColor = add(new ColorSetting("Spieler-Farbe", "", 0xFF4FC3F7))
		.visibleWhen(() -> players.isOn() && this.colorMode.is("Typ"));
	public final BoolSetting monsters = add(new BoolSetting("Monster", "Feindliche Mobs markieren.", true));
	public final ColorSetting monsterColor = add(new ColorSetting("Monster-Farbe", "", 0xFFFF5252))
		.visibleWhen(() -> monsters.isOn() && this.colorMode.is("Typ"));
	public final BoolSetting animals = add(new BoolSetting("Tiere", "Friedliche Tiere markieren.", false));
	public final ColorSetting animalColor = add(new ColorSetting("Tier-Farbe", "", 0xFF69F0AE))
		.visibleWhen(() -> animals.isOn() && this.colorMode.is("Typ"));
	public final BoolSetting items = add(new BoolSetting("Items", "Herumliegende Items markieren.", false));
	public final ColorSetting itemColor = add(new ColorSetting("Item-Farbe", "", 0xFFFFD740))
		.visibleWhen(() -> items.isOn() && this.colorMode.is("Typ"));

	// Farbe
	public final ModeSetting colorMode = add(new ModeSetting("Farbe",
		"Typ: eigene Farbe pro Ziel-Art. Entfernung: nah rot, fern grün.", "Typ", "Typ", "Entfernung"));
	public final NumberSetting greenDistance = add(
		new NumberSetting("Grün ab", "Ab dieser Entfernung ist die Farbe ganz grün.", 48, 8, 256, 4).suffix("m"))
		.visibleWhen(() -> colorMode.is("Entfernung"));

	// Box
	public final NumberSetting lineWidth = add(new NumberSetting("Linienbreite", "Dicke der 3D-Box-Linien.", 2.0, 1.0, 6.0, 0.5))
		.visibleWhen(() -> !mode.is("Glow") && boxStyle.is("3D"));
	public final NumberSetting fillAlpha = add(
		new NumberSetting("Füllung", "Deckkraft der Box-Füllung (0 = keine).", 25, 0, 255, 5))
		.visibleWhen(() -> !mode.is("Glow"));
	public final BoolSetting throughWalls = add(
		new BoolSetting("Durch Wände", "3D-Boxen auch hinter Blöcken anzeigen.", true))
		.visibleWhen(() -> !mode.is("Glow") && boxStyle.is("3D"));

	// Extras
	public final BoolSetting healthBar = add(
		new BoolSetting("Lebensbalken", "Farbiger Lebensbalken links neben dem Ziel.", true));
	public final BoolSetting nametags = add(
		new BoolSetting("Nametags", "Name, Leben und Entfernung über dem Ziel.", true));
	public final NumberSetting nametagScale = add(
		new NumberSetting("Nametag-Größe", "", 1.0, 0.5, 2.0, 0.1).suffix("x"))
		.visibleWhen(nametags::isOn);
	public final BoolSetting nametagHealth = add(new BoolSetting("Leben im Nametag", "", true))
		.visibleWhen(nametags::isOn);
	public final BoolSetting nametagDistance = add(new BoolSetting("Entfernung im Nametag", "", true))
		.visibleWhen(nametags::isOn);
	public final BoolSetting hideVanillaNames = add(
		new BoolSetting("Vanilla-Namen aus", "Blendet die normalen Namen über markierten Zielen aus.", true))
		.visibleWhen(nametags::isOn);
	public final BoolSetting tracers = add(new BoolSetting("Tracer", "Linien vom Fadenkreuz zu den Zielen.", false));
	public final NumberSetting range = add(new NumberSetting("Reichweite", "Maximale Entfernung.", 128, 16, 512, 8)
		.suffix("m"));

	public ESP() {
		super("ESP", "Markiert Spieler, Mobs und Items mit Glow, Boxen, Nametags und Lebensbalken.", Category.RENDER);
	}

	@Override
	public String getSuffix() {
		return mode.is("Glow") ? "Glow" : mode.get() + " " + boxStyle.get();
	}

	public boolean usesGlow() {
		return isEnabled() && !mode.is("Box");
	}

	private boolean uses3DBox() {
		return !mode.is("Glow") && boxStyle.is("3D");
	}

	private boolean uses2DBox() {
		return !mode.is("Glow") && boxStyle.is("2D");
	}

	/** Ob das Entity markiert wird (Art aktiviert, lebt, in Reichweite). */
	public boolean isTarget(Entity entity) {
		if (entity == null || entity == mc.player || !entity.isAlive() || mc.player == null) {
			return false;
		}
		if (entity.distanceToSqr(mc.player) > range.get() * range.get()) {
			return false;
		}
		if (entity instanceof Player) {
			return players.isOn();
		}
		if (entity instanceof Enemy) {
			return monsters.isOn();
		}
		if (entity instanceof Animal) {
			return animals.isOn();
		}
		if (entity instanceof ItemEntity) {
			return items.isOn();
		}
		return false;
	}

	/** Liefert die Farbe für ein Entity oder 0, wenn es nicht markiert werden soll. */
	public int getColor(Entity entity) {
		if (!isTarget(entity)) {
			return 0;
		}
		if (colorMode.is("Entfernung")) {
			double dist = Math.sqrt(entity.distanceToSqr(mc.player));
			float t = (float) Math.clamp(dist / greenDistance.get(), 0.0, 1.0);
			return Theme.mix(NEAR_COLOR, FAR_COLOR, t);
		}
		if (entity instanceof Player) {
			return playerColor.getArgb() | 0xFF000000;
		}
		if (entity instanceof Enemy) {
			return monsterColor.getArgb() | 0xFF000000;
		}
		if (entity instanceof Animal) {
			return animalColor.getArgb() | 0xFF000000;
		}
		return itemColor.getArgb() | 0xFF000000;
	}

	/** Für den Mixin, der die normalen Namen ausblendet. */
	public boolean hidesVanillaName(Entity entity) {
		return isEnabled() && nametags.isOn() && hideVanillaNames.isOn() && isTarget(entity);
	}

	private static AABB lerpedBox(Entity entity, float pt) {
		double x = Mth.lerp(pt, entity.xOld, entity.getX());
		double y = Mth.lerp(pt, entity.yOld, entity.getY());
		double z = Mth.lerp(pt, entity.zOld, entity.getZ());
		Vec3 offset = new Vec3(x - entity.getX(), y - entity.getY(), z - entity.getZ());
		return entity.getBoundingBox().move(offset);
	}

	// ---------------------------------------------------------------- 3D

	@Override
	public void onRender3D(Render3D r) {
		if (!inGame()) {
			return;
		}
		float pt = r.partialTicks();
		boolean box = uses3DBox();
		boolean tracer = tracers.isOn();
		if (!box && !tracer) {
			return;
		}
		float width = lineWidth.getFloat();
		int fill = fillAlpha.getInt();

		for (Entity entity : mc.level.entitiesForRendering()) {
			int color = getColor(entity);
			if (color == 0) {
				continue;
			}
			AABB bb = lerpedBox(entity, pt).inflate(0.05);
			if (box) {
				r.outlineBox(bb, color, width, throughWalls.isOn());
				if (fill > 0) {
					r.fillBox(bb, (fill << 24) | (color & 0xFFFFFF), throughWalls.isOn());
				}
			}
			if (tracer) {
				r.tracer(bb.getCenter(), (200 << 24) | (color & 0xFFFFFF), 1.5f);
			}
		}
	}

	// ---------------------------------------------------------------- 2D

	private record Target(Entity entity, int color, double x1, double y1, double x2, double y2, double depth) {
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float pt) {
		if (!inGame()) {
			return;
		}
		boolean box2d = uses2DBox();
		if (!box2d && !nametags.isOn() && !healthBar.isOn()) {
			return;
		}

		int sw = g.guiWidth();
		int sh = g.guiHeight();
		Projection.Projector projector = Projection.create(sw, sh);
		List<Target> targets = new ArrayList<>();

		for (Entity entity : mc.level.entitiesForRendering()) {
			int color = getColor(entity);
			if (color == 0) {
				continue;
			}
			AABB bb = lerpedBox(entity, pt).inflate(0.1, 0.05, 0.1);
			double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE;
			double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
			double depth = Double.MAX_VALUE;
			boolean visible = true;
			for (int i = 0; i < 8 && visible; i++) {
				double px = (i & 1) == 0 ? bb.minX : bb.maxX;
				double py = (i & 2) == 0 ? bb.minY : bb.maxY;
				double pz = (i & 4) == 0 ? bb.minZ : bb.maxZ;
				double[] s = projector.project(px, py, pz);
				if (s == null) {
					visible = false;
					break;
				}
				minX = Math.min(minX, s[0]);
				minY = Math.min(minY, s[1]);
				maxX = Math.max(maxX, s[0]);
				maxY = Math.max(maxY, s[1]);
				depth = Math.min(depth, s[2]);
			}
			if (!visible || maxX < 0 || maxY < 0 || minX > sw || minY > sh) {
				continue;
			}
			targets.add(new Target(entity, color, minX, minY, maxX, maxY, depth));
		}

		// Weit entfernte zuerst, damit nahe Ziele oben liegen.
		targets.sort((a, b) -> Double.compare(b.depth(), a.depth()));

		Font font = mc.font;
		int fill = fillAlpha.getInt();
		for (Target t : targets) {
			int x1 = (int) Math.round(t.x1());
			int y1 = (int) Math.round(t.y1());
			int x2 = (int) Math.round(t.x2());
			int y2 = (int) Math.round(t.y2());
			if (x2 - x1 < 2 || y2 - y1 < 2) {
				continue;
			}

			if (box2d) {
				if (fill > 0) {
					g.fill(x1, y1, x2, y2, (fill << 24) | (t.color() & 0xFFFFFF));
				}
				frame(g, x1 - 1, y1 - 1, x2 + 1, y2 + 1, 0xC0000000);
				frame(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, 0xC0000000);
				frame(g, x1, y1, x2, y2, t.color());
			}

			if (healthBar.isOn() && t.entity() instanceof LivingEntity living) {
				drawHealthBar(g, living, x1, y1, y2);
			}

			if (nametags.isOn()) {
				drawNametag(g, font, t, (x1 + x2) / 2, y1);
			}
		}
	}

	private static void frame(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
		g.fill(x1, y1, x2, y1 + 1, color);
		g.fill(x1, y2 - 1, x2, y2, color);
		g.fill(x1, y1 + 1, x1 + 1, y2 - 1, color);
		g.fill(x2 - 1, y1 + 1, x2, y2 - 1, color);
	}

	private static float healthRatio(LivingEntity living) {
		float max = Math.max(1f, living.getMaxHealth());
		return Math.clamp(living.getHealth() / max, 0f, 1f);
	}

	private static int healthColor(float ratio) {
		if (ratio > 0.5f) {
			return Theme.mix(0xFFFFD43B, 0xFF3BFF6A, (ratio - 0.5f) * 2f);
		}
		return Theme.mix(0xFFFF3B3B, 0xFFFFD43B, ratio * 2f);
	}

	private void drawHealthBar(GuiGraphicsExtractor g, LivingEntity living, int x1, int y1, int y2) {
		float ratio = healthRatio(living);
		int bx2 = x1 - 3;
		int bx1 = bx2 - 2;
		g.fill(bx1 - 1, y1 - 1, bx2 + 1, y2 + 1, 0xC0000000);
		int filled = Math.round((y2 - y1) * ratio);
		g.fill(bx1, y2 - filled, bx2, y2, healthColor(ratio));

		float absorption = living.getAbsorptionAmount();
		if (absorption > 0) {
			float absRatio = Math.clamp(absorption / Math.max(1f, living.getMaxHealth()), 0f, 1f);
			int absH = Math.round((y2 - y1) * absRatio);
			g.fill(bx1, y2 - absH, bx2, y2, 0xD0FFC21A);
		}
	}

	private void drawNametag(GuiGraphicsExtractor g, Font font, Target t, int centerX, int top) {
		Entity entity = t.entity();
		StringBuilder text = new StringBuilder(entity.getName().getString());
		if (nametagHealth.isOn() && entity instanceof LivingEntity living) {
			float hp = living.getHealth() + living.getAbsorptionAmount();
			float ratio = healthRatio(living);
			String code = ratio > 0.66f ? "§a" : ratio > 0.33f ? "§e" : "§c";
			text.append(' ').append(code).append(String.format(Locale.ROOT, "%.1f", hp)).append("❤");
		}
		if (nametagDistance.isOn()) {
			double dist = Math.sqrt(entity.distanceToSqr(mc.player));
			text.append(" §7").append(Math.round(dist)).append('m');
		}
		String s = text.toString();

		float scale = nametagScale.getFloat();
		int tw = font.width(s);
		int bw = tw + 6;
		int bh = 12;

		g.pose().pushMatrix();
		g.pose().translate(centerX, top - 3 - bh * scale);
		g.pose().scale(scale);
		int left = -bw / 2;
		g.fill(left, 0, left + bw, bh, 0xB0101014);
		g.fill(left, bh - 1, left + bw, bh, t.color());
		g.text(font, s, left + 3, 2, 0xFFFFFFFF, true);
		g.pose().popMatrix();
	}
}
