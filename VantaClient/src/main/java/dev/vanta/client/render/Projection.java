package dev.vanta.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import dev.vanta.client.mixin.GameRendererAccessor;

/**
 * Rechnet Weltkoordinaten in GUI-Koordinaten um (für 2D-Boxen und Nametags).
 * Nutzt dieselben Matrizen wie das Zeichnen der Welt, deshalb bleiben Schilder und Rahmen auch beim Laufen am Ziel.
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
		/** So weit vor der Kamera wird abgeschnitten. */
		private static final float NEAR = 0.05f;

		private final double cx, cy, cz;
		/** Blickdrehung, Wackeln beim Laufen und Sichtfeld in einem, genau wie beim Zeichnen der Welt. */
		private final Matrix4f matrix;
		private final double w, h;
		/** Werden bei jedem Aufruf überschrieben, damit beim Zeichnen kein Müll entsteht. */
		private final double[] result = new double[3];
		private final double[] bounds = new double[5];
		private final Vector4f point = new Vector4f();
		private final float[] corners = new float[8 * 3];

		private Projector(int screenW, int screenH) {
			Minecraft mc = Minecraft.getInstance();
			GameRenderState state = mc.gameRenderer.getGameRenderState();
			CameraRenderState camera = state.levelRenderState.cameraRenderState;
			cx = camera.pos.x;
			cy = camera.pos.y;
			cz = camera.pos.z;

			PoseStack bob = new PoseStack();
			GameRendererAccessor renderer = (GameRendererAccessor) mc.gameRenderer;
			renderer.vanta$bobHurt(camera, bob);
			if (state.optionsRenderState.bobView) {
				renderer.vanta$bobView(camera, bob);
			}
			matrix = new Matrix4f(camera.projectionMatrix).mul(bob.last().pose()).mul(camera.viewRotationMatrix);

			// Die GUI-Größe ist aufgerundet, das Bild nicht
			double guiScale = Math.max(1, mc.getWindow().getGuiScale());
			double exactW = mc.getWindow().getWidth() / guiScale;
			double exactH = mc.getWindow().getHeight() / guiScale;
			w = Math.abs(exactW - screenW) < 1 ? exactW : screenW;
			h = Math.abs(exactH - screenH) < 1 ? exactH : screenH;
		}

		private void transform(double x, double y, double z) {
			matrix.transform((float) (x - cx), (float) (y - cy), (float) (z - cz), 1f, point);
		}

		private double screenX(double x, double depth) {
			return (x / depth + 1.0) * 0.5 * w;
		}

		private double screenY(double y, double depth) {
			return (1.0 - y / depth) * 0.5 * h;
		}

		/** @return {x, y, Tiefe} oder null, wenn der Punkt hinter der Kamera liegt. Gilt nur bis zum nächsten Aufruf. */
		public double[] project(double x, double y, double z) {
			transform(x, y, z);
			if (point.w < NEAR) {
				return null;
			}
			result[0] = screenX(point.x, point.w);
			result[1] = screenY(point.y, point.w);
			result[2] = point.w;
			return result;
		}

		/**
		 * Kleinster Rahmen auf dem Bildschirm um eine Box. Was hinter der Kamera liegt, wird abgeschnitten, damit der
		 * Rahmen auch bei sehr nahen Zielen bleibt.
		 *
		 * @return {x1, y1, x2, y2, Tiefe} oder null, wenn nichts davon zu sehen ist. Gilt nur bis zum nächsten Aufruf.
		 */
		public double[] project(AABB box) {
			bounds[0] = bounds[1] = bounds[4] = Double.MAX_VALUE;
			bounds[2] = bounds[3] = -Double.MAX_VALUE;
			for (int i = 0; i < 8; i++) {
				transform((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY,
					(i & 4) == 0 ? box.minZ : box.maxZ);
				corners[i * 3] = point.x;
				corners[i * 3 + 1] = point.y;
				corners[i * 3 + 2] = point.w;
				if (point.w >= NEAR) {
					include(point.x, point.y, point.w);
				}
			}
			// Kanten, die durch die Ebene vor der Kamera gehen, enden genau dort
			for (int i = 0; i < 8; i++) {
				for (int bit = 1; bit < 8; bit <<= 1) {
					if ((i & bit) != 0) {
						continue;
					}
					int a = i * 3;
					int b = (i | bit) * 3;
					float da = corners[a + 2];
					float db = corners[b + 2];
					if (da < NEAR != db < NEAR) {
						float t = (NEAR - da) / (db - da);
						include(corners[a] + (corners[b] - corners[a]) * t,
							corners[a + 1] + (corners[b + 1] - corners[a + 1]) * t, NEAR);
					}
				}
			}
			boolean visible = bounds[4] != Double.MAX_VALUE && bounds[2] >= 0 && bounds[3] >= 0 && bounds[0] <= w
				&& bounds[1] <= h;
			return visible ? bounds : null;
		}

		private void include(double x, double y, double depth) {
			double sx = screenX(x, depth);
			double sy = screenY(y, depth);
			bounds[0] = Math.min(bounds[0], sx);
			bounds[1] = Math.min(bounds[1], sy);
			bounds[2] = Math.max(bounds[2], sx);
			bounds[3] = Math.max(bounds[3], sy);
			bounds[4] = Math.min(bounds[4], depth);
		}

		/** Liegt der Punkt auf dem Bildschirm oder höchstens margin daneben? */
		public boolean isOnScreen(double[] point, int margin) {
			return point[0] > -margin && point[0] < w + margin && point[1] > -margin && point[1] < h + margin;
		}
	}
}
