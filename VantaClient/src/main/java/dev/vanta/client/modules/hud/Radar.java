package dev.vanta.client.modules.hud;

import com.google.gson.JsonObject;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import dev.vanta.client.gui.Theme;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.setting.NumberSetting;
import dev.vanta.client.gui.QuadBatch;

/** Kleine Karte mit Spielern und Mobs um dich herum. Oben ist immer deine Blickrichtung. */
public class Radar extends HudModule {
	public final NumberSetting size = add(new NumberSetting("Kartengröße", "Größe der Karte.", 90, 50, 180, 5)
		.suffix("px").formerly("Größe"));
	public final NumberSetting range = add(new NumberSetting("Reichweite", "Wie weit die Karte reicht.", 48, 16, 128, 8).suffix("m"));
	public final BoolSetting players = add(new BoolSetting("Spieler", "Andere Spieler anzeigen.", true));
	public final BoolSetting hostiles = add(new BoolSetting("Monster", "Feindliche Mobs anzeigen.", true));
	public final BoolSetting animals = add(new BoolSetting("Tiere", "Tiere und andere friedliche Mobs anzeigen.", false));
	public final BoolSetting items = add(new BoolSetting("Items", "Herumliegende Items anzeigen.", false));

	public Radar() {
		super("Radar", "Kleine Karte mit Spielern und Mobs um dich herum.", 0.99, 0.97);
	}

	/** Früher hießen Kartengröße und Skalierung gleich, gespeichert wurde nur die Kartengröße. */
	@Override
	public void migrate(JsonObject settings) {
		if (!settings.has(size.getName())) {
			scale.reset();
		}
	}

	private int colorOf(Entity e) {
		if (e instanceof Player) {
			return players.isOn() ? 0xFFFF4D4D : 0;
		}
		if (e instanceof Enemy) {
			return hostiles.isOn() ? 0xFFFFA726 : 0;
		}
		if (e instanceof Animal) {
			return animals.isOn() ? 0xFF66BB6A : 0;
		}
		if (e instanceof ItemEntity) {
			return items.isOn() ? 0xFFE0E0E0 : 0;
		}
		return 0;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		int s = size.getInt();
		int x0 = x + 2;
		int y0 = y + 2;
		int cx = x0 + s / 2;
		int cy = y0 + s / 2;
		panel(g, x0, y0, s, s);
		g.fill(cx, y0 + 2, cx + 1, y0 + s - 1, 0x30FFFFFF);
		g.fill(x0 + 1, cy, x0 + s - 1, cy + 1, 0x30FFFFFF);

		double r = range.get();
		double scale = (s / 2.0 - 3) / r;
		double yaw = Math.toRadians(mc.player.getYRot());
		double sin = Math.sin(yaw);
		double cos = Math.cos(yaw);
		double px = mc.player.getX();
		double pz = mc.player.getZ();

		QuadBatch dots = QuadBatch.begin();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e == mc.player) {
				continue;
			}
			int color = colorOf(e);
			if (color == 0) {
				continue;
			}
			double dx = e.getX() - px;
			double dz = e.getZ() - pz;
			if (dx * dx + dz * dz > r * r) {
				continue;
			}
			double forward = -dx * sin + dz * cos;
			double right = -dx * cos - dz * sin;
			int ex = cx + (int) Math.round(right * scale);
			int ey = cy - (int) Math.round(forward * scale);
			int d = e instanceof Player ? 2 : 1;
			dots.fill(ex - d, ey - d, ex + d + 1, ey + d + 1, color);
		}
		dots.end(g);
		// Du selbst: kleiner Pfeil nach oben
		g.fill(cx, cy - 3, cx + 1, cy + 2, Theme.accent());
		g.fill(cx - 1, cy - 1, cx + 2, cy + 1, Theme.accent());
		g.fill(cx - 2, cy + 1, cx + 3, cy + 2, Theme.accent());

		width = s + 4;
		height = s + 4;
	}
}
