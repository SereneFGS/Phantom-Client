package dev.phantom.client.modules.render;

import java.util.List;
import java.util.Map;
import java.util.HashMap;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.render.Projection;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.waypoints.WaypointManager;
import dev.phantom.client.waypoints.WaypointManager.Waypoint;
import dev.phantom.client.gui.LabelText;
import dev.phantom.client.gui.QuadBatch;

public class Waypoints extends Module {
	public final BoolSetting beam = add(new BoolSetting("Strahl", "Lichtstrahl in den Himmel über dem Wegpunkt.", true));
	public final BoolSetting box = add(new BoolSetting("Box", "Box am Wegpunkt.", true));
	public final BoolSetting labels = add(new BoolSetting("Namen", "Name und Entfernung auf dem Bildschirm.", true));
	public final NumberSetting labelScale = add(new NumberSetting("Namensgröße", "Größe der Schilder.", 1.0, 0.5, 2.0, 0.1).suffix("x"))
		.visibleWhen(labels::isOn);

	public Waypoints() {
		super("Waypoints", "Wegpunkte anzeigen. Befehle: /wp add <Name>, /wp remove <Name>, /wp list, /wp clear",
			Category.RENDER);
	}

	@Override
	public void onRender3D(Render3D r) {
		if (!inGame()) {
			return;
		}
		for (Waypoint w : WaypointManager.visible()) {
			int c = w.color();
			if (box.isOn()) {
				AABB b = new AABB(w.x(), w.y(), w.z(), w.x() + 1, w.y() + 1, w.z() + 1);
				r.box(b, (50 << 24) | (c & 0xFFFFFF), c, 2f, true);
			}
			if (beam.isOn()) {
				Vec3 from = new Vec3(w.x() + 0.5, w.y() + 1, w.z() + 0.5);
				Vec3 to = new Vec3(w.x() + 0.5, w.y() + 256, w.z() + 0.5);
				r.line(from, to, (170 << 24) | (c & 0xFFFFFF), 3f, true);
			}
		}
	}

	private final Map<Waypoint, LabelText> labelCache = new HashMap<>();

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float pt) {
		if (!inGame() || !labels.isOn()) {
			return;
		}
		List<Waypoint> list = WaypointManager.visible();
		if (list.isEmpty()) {
			return;
		}
		QuadBatch batch = QuadBatch.begin();
		Projection.Projector projector = Projection.create(g.guiWidth(), g.guiHeight());
		float scale = labelScale.getFloat();
		for (Waypoint w : list) {
			double[] s = projector.project(w.x() + 0.5, w.y() + 1.6, w.z() + 0.5);
			if (s == null) {
				continue;
			}
			double dx = w.x() + 0.5 - mc.player.getX();
			double dy = w.y() - mc.player.getY();
			double dz = w.z() + 0.5 - mc.player.getZ();
			LabelText label = labelCache.computeIfAbsent(w, k -> new LabelText(w.name()));
			batch.label(label.distance(Math.sqrt(dx * dx + dy * dy + dz * dz)), (float) s[0], (float) s[1], scale, w.color());
		}
		batch.end(g);
		if (labelCache.size() > list.size() + 50) {
			labelCache.clear(); // gelöschte Wegpunkte vergessen
		}
	}
}
