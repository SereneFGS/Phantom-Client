package dev.phantom.client.render;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Rechnet Weltkoordinaten in GUI-Koordinaten um (für 2D-Boxen und Nametags).
 * Nutzt Kameraposition, -drehung und das zuletzt verwendete Sichtfeld.
 */
public final class Projection {
	private Projection() {
	}

	private static float fov = 70f;

	/** Wird aus der Kamera mit dem endgültigen Sichtfeld (inkl. Zoom) aufgerufen. */
	public static void setFov(float value) {
		if (value > 1f && value < 179f) {
			fov = value;
		}
	}

	/** Tangens des halben senkrechten Sichtfelds. */
	public static float tanHalfFov() {
		return (float) Math.tan(Math.toRadians(fov) / 2.0);
	}

	public static Projector create(int screenW, int screenH) {
		return new Projector(screenW, screenH);
	}

	public static final class Projector {
		private final double cx, cy, cz;
		private final double rx, ry, rz;
		private final double ux, uy, uz;
		private final double fx, fy, fz;
		private final double tanHalf;
		private final double aspect;
		private final int w, h;
		/** Wird bei jedem Aufruf überschrieben, damit beim Zeichnen kein Müll entsteht. */
		private final double[] result = new double[3];

		private Projector(int screenW, int screenH) {
			Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
			Vec3 pos = camera.position();
			cx = pos.x;
			cy = pos.y;
			cz = pos.z;

			double yaw = Math.toRadians(camera.yRot());
			double pitch = Math.toRadians(camera.xRot());

			// Blickrichtung
			fx = -Math.sin(yaw) * Math.cos(pitch);
			fy = -Math.sin(pitch);
			fz = Math.cos(yaw) * Math.cos(pitch);
			// rechts
			rx = -Math.cos(yaw);
			ry = 0;
			rz = -Math.sin(yaw);
			// oben = rechts x vorne
			ux = ry * fz - rz * fy;
			uy = rz * fx - rx * fz;
			uz = rx * fy - ry * fx;

			tanHalf = Math.tan(Math.toRadians(fov) / 2.0);
			w = screenW;
			h = screenH;
			aspect = screenH > 0 ? screenW / (double) screenH : 1.0;
		}

		/** @return {x, y, Tiefe} oder null, wenn der Punkt hinter der Kamera liegt. Gilt nur bis zum nächsten Aufruf. */
		public double[] project(double x, double y, double z) {
			double dx = x - cx;
			double dy = y - cy;
			double dz = z - cz;
			double depth = dx * fx + dy * fy + dz * fz;
			if (depth < 0.05) {
				return null;
			}
			double sx = dx * rx + dy * ry + dz * rz;
			double sy = dx * ux + dy * uy + dz * uz;
			double ndcX = sx / (depth * tanHalf * aspect);
			double ndcY = sy / (depth * tanHalf);
			result[0] = (ndcX + 1.0) * 0.5 * w;
			result[1] = (1.0 - ndcY) * 0.5 * h;
			result[2] = depth;
			return result;
		}

		/** Liegt der Punkt auf dem Bildschirm oder höchstens margin daneben? */
		public boolean isOnScreen(double[] point, int margin) {
			return point[0] > -margin && point[0] < w + margin && point[1] > -margin && point[1] < h + margin;
		}
	}
}
