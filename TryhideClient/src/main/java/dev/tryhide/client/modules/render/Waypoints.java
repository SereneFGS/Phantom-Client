package dev.tryhide.client.modules.render;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.render.Projection;
import dev.tryhide.client.render.Render3D;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.setting.NumberSetting;
import dev.tryhide.client.waypoints.WaypointManager;
import dev.tryhide.client.waypoints.WaypointManager.Waypoint;

public class Waypoints extends Module {
	public final BoolSetting beam = add(new BoolSetting("Strahl", "Lichtstrahl in den Himmel über dem Wegpunkt.", true));
	public final BoolSetting box = add(new BoolSetting("Box", "Box am Wegpunkt.", true));
	public final BoolSetting labels = add(new BoolSetting("Namen", "Name und Entfernung auf dem Bildschirm.", true));
	public final NumberSetting labelScale = add(new NumberSetting("Namensgröße", "", 1.0, 0.5, 2.0, 0.1).suffix("x"))
		.visibleWhen(labels::isOn);

	public Waypoints() {
		super("Waypoints", "Wegpunkte anzeigen. Befehle: /wp add <Name>, /wp remove <Name>, /wp list, /wp clear",
			Category.RENDER);
	}

	@Override
	public String getSuffix() {
		return inGame() ? Integer.toString(WaypointManager.visible().size()) : null;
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
				r.fillBox(b, (50 << 24) | (c & 0xFFFFFF), true);
				r.outlineBox(b, c, 2f, true);
			}
			if (beam.isOn()) {
				Vec3 from = new Vec3(w.x() + 0.5, w.y() + 1, w.z() + 0.5);
				Vec3 to = new Vec3(w.x() + 0.5, w.y() + 256, w.z() + 0.5);
				r.line(from, to, (170 << 24) | (c & 0xFFFFFF), 3f, true);
			}
		}
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float pt) {
		if (!inGame() || !labels.isOn()) {
			return;
		}
		List<Waypoint> list = WaypointManager.visible();
		if (list.isEmpty()) {
			return;
		}
		Font font = mc.font;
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
			long dist = Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));
			String text = w.name() + " \u00a77" + dist + "m";
			int tw = font.width(text);
			int bw = tw + 6;
			g.pose().pushMatrix();
			g.pose().translate((float) s[0], (float) s[1]);
			g.pose().scale(scale);
			g.fill(-bw / 2, -12, -bw / 2 + bw, 0, 0xB0101014);
			g.fill(-bw / 2, -1, -bw / 2 + bw, 0, w.color());
			g.text(font, text, -bw / 2 + 3, -10, 0xFFFFFFFF, true);
			g.pose().popMatrix();
		}
	}
}
