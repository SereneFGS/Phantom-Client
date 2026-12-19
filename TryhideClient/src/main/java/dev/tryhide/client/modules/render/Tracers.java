package dev.tryhide.client.modules.render;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.gui.Theme;
import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.render.Render3D;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.ColorSetting;
import dev.tryhide.client.setting.ModeSetting;
import dev.tryhide.client.setting.NumberSetting;

/**
 * Linien vom Fadenkreuz zu Spielern (und optional Mobs), durch Wände sichtbar.
 */
public class Tracers extends Module {
	public final BoolSetting players = add(new BoolSetting("Spieler", "", true));
	public final BoolSetting monsters = add(new BoolSetting("Monster", "", false));
	public final BoolSetting animals = add(new BoolSetting("Tiere", "", false));
	public final ModeSetting colorMode = add(new ModeSetting("Farbe",
		"Fest: eine Farbe. Entfernung: nah rot, fern grün. Akzent: Client-Farbe.", "Entfernung", "Fest", "Entfernung",
		"Akzent"));
	public final ColorSetting color = add(new ColorSetting("Linienfarbe", "", 0xFFFFFFFF))
		.visibleWhen(() -> colorMode.is("Fest"));
	public final NumberSetting width = add(new NumberSetting("Linienbreite", "", 1.5, 0.5, 5.0, 0.5));
	public final NumberSetting alpha = add(new NumberSetting("Deckkraft", "", 200, 30, 255, 5));
	public final ModeSetting target = add(new ModeSetting("Ziel", "Wohin die Linie zeigt.", "Körper", "Füße", "Körper", "Kopf"));
	public final NumberSetting range = add(new NumberSetting("Reichweite", "", 256, 16, 512, 8).suffix("m"));

	public Tracers() {
		super("Tracers", "Linien vom Fadenkreuz zu Spielern, auch durch Wände.", Category.RENDER);
	}

	private boolean wanted(Entity e) {
		if (e == mc.player || !e.isAlive()) {
			return false;
		}
		if (e instanceof Player) {
			return players.isOn();
		}
		if (e instanceof Enemy) {
			return monsters.isOn();
		}
		if (e instanceof Animal) {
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
		int a = alpha.getInt();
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
			r.tracer(new Vec3(x, ty, z), (a << 24) | rgb, w);
		}
	}
}
