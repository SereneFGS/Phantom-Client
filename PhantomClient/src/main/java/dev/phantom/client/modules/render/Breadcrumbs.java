package dev.phantom.client.modules.render;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;

import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ColorSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Zeichnet eine Spur hinter dir her, damit du den Weg zurückfindest.
 */
public class Breadcrumbs extends Module {
	public final NumberSetting maxPoints = add(
		new NumberSetting("Länge", "Wie viele Punkte die Spur höchstens hat.", 1000, 100, 10000, 100));
	public final NumberSetting spacing = add(
		new NumberSetting("Abstand", "Abstand zwischen zwei Punkten.", 1.0, 0.25, 5.0, 0.25).suffix("m"));
	public final ColorSetting color = add(new ColorSetting("Farbe", "Farbe der Anzeige.", 0xE0FF4FD8));
	public final NumberSetting width = add(new NumberSetting("Linienbreite", "Dicke der Linien.", 2.0, 1.0, 6.0, 0.5));
	public final BoolSetting throughWalls = add(new BoolSetting("Durch Wände", "Spur auch hinter Blöcken zeigen.", true));

	private final Deque<Vec3> points = new ArrayDeque<>();
	private Object lastLevel;

	public Breadcrumbs() {
		super("Breadcrumbs", "Zeichnet eine Spur hinter dir her.", Category.RENDER);
	}

	@Override
	protected void onDisable() {
		points.clear();
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			points.clear();
			return;
		}
		if (lastLevel != mc.level) {
			lastLevel = mc.level;
			points.clear();
		}
		Vec3 pos = new Vec3(mc.player.getX(), mc.player.getY() + 0.1, mc.player.getZ());
		Vec3 last = points.peekLast();
		double s = spacing.get();
		if (last == null || last.distanceToSqr(pos) >= s * s) {
			points.addLast(pos);
		}
		while (points.size() > maxPoints.getInt()) {
			points.removeFirst();
		}
	}

	@Override
	public void onRender3D(Render3D r) {
		if (points.size() < 2) {
			return;
		}
		int c = color.getArgb();
		float w = width.getFloat();
		boolean seeThrough = throughWalls.isOn();
		Iterator<Vec3> it = points.iterator();
		Vec3 prev = it.next();
		while (it.hasNext()) {
			Vec3 next = it.next();
			r.line(prev, next, c, w, seeThrough);
			prev = next;
		}
	}
}
