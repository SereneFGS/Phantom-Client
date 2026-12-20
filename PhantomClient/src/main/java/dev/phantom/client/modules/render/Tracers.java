package dev.phantom.client.modules.render;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.gui.Theme;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.modules.combat.AntiBot;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ColorSetting;
import dev.phantom.client.setting.ModeSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Dünne Linien zu Spielern (und optional Mobs), durch Wände sichtbar.
 */
public class Tracers extends Module {
	public final BoolSetting players = add(new BoolSetting("Spieler", "Andere Spieler anzeigen.", true));
	public final BoolSetting monsters = add(new BoolSetting("Monster", "Feindliche Mobs anzeigen.", false));
	public final BoolSetting animals = add(new BoolSetting("Tiere", "Friedliche Mobs: Tiere, Dorfbewohner, Golems.", false));
	public final ModeSetting colorMode = add(new ModeSetting("Farbmodus",
		"Fest: eine Farbe. Entfernung: nah rot, fern grün. Akzent: Client-Farbe.", "Fest", "Fest", "Entfernung",
		"Akzent"));
	public final ColorSetting color = add(
		new ColorSetting("Farbe", "Farbe der Linien. Der unterste Regler ist die Deckkraft.", 0xB4FFFFFF));
	public final NumberSetting width = add(
		new NumberSetting("Linienstärke", "Breite der Linien in Pixeln.", 1.0, 0.5, 5.0, 0.5).suffix("px"));
	public final ModeSetting start = add(
		new ModeSetting("Startpunkt", "Wo die Linien beginnen.", "Fadenkreuz", "Fadenkreuz", "Füße"));
	public final ModeSetting target = add(new ModeSetting("Ziel", "Wohin die Linie zeigt.", "Körper", "Füße", "Körper", "Kopf"));
	public final NumberSetting range = add(new NumberSetting("Reichweite", "Maximale Entfernung.", 256, 16, 512, 8).suffix("m"));

	public Tracers() {
		super("Tracers", "Dünne Linien zu Spielern, auch durch Wände.", Category.RENDER);
	}

	private boolean wanted(Entity e) {
		if (e == mc.player || !e.isAlive()) {
			return false;
		}
		if (e instanceof Player player) {
			return players.isOn() && !AntiBot.isBot(player);
		}
		if (e instanceof Enemy) {
			return monsters.isOn();
		}
		if (e instanceof Mob) {
			return animals.isOn();
		}
		return false;
	}

	@Override
	public void onRender3D(Render3D r) {
		if (!inGame()) {
			return;
		}
		float pt = r.partialTicks();
		double maxSq = range.get() * range.get();
		int a = color.getAlpha();
		boolean fromFeet = start.is("Füße");
		// In der Ego-Sicht liegen die Füße genau unter der Kamera, dort beginnen die Linien am unteren Bildschirmrand
		Vec3 feet = fromFeet && !mc.options.getCameraType().isFirstPerson() ? mc.player.getPosition(pt) : null;
		float w = width.getFloat();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!wanted(e)) {
				continue;
			}
			double distSq = e.distanceToSqr(mc.player);
			if (distSq > maxSq) {
				continue;
			}
			double x = Mth.lerp(pt, e.xOld, e.getX());
			double y = Mth.lerp(pt, e.yOld, e.getY());
			double z = Mth.lerp(pt, e.zOld, e.getZ());
			double height = e.getBoundingBox().maxY - e.getBoundingBox().minY;
			double ty = switch (target.get()) {
				case "Füße" -> y;
				case "Kopf" -> y + height * 0.9;
				default -> y + height * 0.5;
			};
			int rgb = switch (colorMode.get()) {
				case "Fest" -> color.getRgb();
				case "Akzent" -> Theme.accent() & 0xFFFFFF;
				default -> Theme.mix(0xFFFF3B3B, 0xFF3BFF6A, (float) Math.clamp(Math.sqrt(distSq) / 48.0, 0, 1))
					& 0xFFFFFF;
			};
			Vec3 to = new Vec3(x, ty, z);
			if (feet != null) {
				r.line(feet, to, (a << 24) | rgb, w, true);
			} else if (fromFeet) {
				r.tracerFromBottom(to, (a << 24) | rgb, w);
			} else {
				r.tracer(to, (a << 24) | rgb, w);
			}
		}
	}
}
