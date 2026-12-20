package dev.phantom.client.render;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Sammelt Boxen und Linien eines Frames und zeichnet sie gebündelt.
 * Alle Koordinaten werden in Weltkoordinaten übergeben.
 */
public final class Render3D {
	private record Fill(AABB box, int color, boolean seeThrough) {
	}

	private record Line(float x1, float y1, float z1, float x2, float y2, float z2, int color, float width,
		boolean seeThrough) {
	}

	private final PoseStack poseStack;
	private final MultiBufferSource.BufferSource bufferSource;
	private final Vec3 camera;
	/** Blickrichtung der Kamera. */
	private final float lookX;
	private final float lookY;
	private final float lookZ;
	private final float partialTicks;

	private final List<Fill> fills = new ArrayList<>();
	private final List<Line> lines = new ArrayList<>();

	public Render3D(PoseStack poseStack, MultiBufferSource.BufferSource bufferSource, Vec3 camera, float cameraYaw,
		float cameraPitch, float partialTicks) {
		this.poseStack = poseStack;
		this.bufferSource = bufferSource;
		this.camera = camera;
		float yaw = cameraYaw * Mth.DEG_TO_RAD;
		float pitch = cameraPitch * Mth.DEG_TO_RAD;
		this.lookX = -Mth.sin(yaw) * Mth.cos(pitch);
		this.lookY = -Mth.sin(pitch);
		this.lookZ = Mth.cos(yaw) * Mth.cos(pitch);
		this.partialTicks = partialTicks;
	}

	public float partialTicks() {
		return partialTicks;
	}

	public Vec3 camera() {
		return camera;
	}

	public void fillBox(AABB box, int argb, boolean seeThrough) {
		if ((argb >>> 24) == 0) {
			return;
		}
		fills.add(new Fill(box.move(-camera.x, -camera.y, -camera.z), argb, seeThrough));
	}

	public void outlineBox(AABB worldBox, int argb, float width, boolean seeThrough) {
		if ((argb >>> 24) == 0) {
			return;
		}
		AABB b = worldBox.move(-camera.x, -camera.y, -camera.z);
		float x1 = (float) b.minX, y1 = (float) b.minY, z1 = (float) b.minZ;
		float x2 = (float) b.maxX, y2 = (float) b.maxY, z2 = (float) b.maxZ;

		// unten
		rel(x1, y1, z1, x2, y1, z1, argb, width, seeThrough);
		rel(x2, y1, z1, x2, y1, z2, argb, width, seeThrough);
		rel(x2, y1, z2, x1, y1, z2, argb, width, seeThrough);
		rel(x1, y1, z2, x1, y1, z1, argb, width, seeThrough);
		// oben
		rel(x1, y2, z1, x2, y2, z1, argb, width, seeThrough);
		rel(x2, y2, z1, x2, y2, z2, argb, width, seeThrough);
		rel(x2, y2, z2, x1, y2, z2, argb, width, seeThrough);
		rel(x1, y2, z2, x1, y2, z1, argb, width, seeThrough);
		// Kanten
		rel(x1, y1, z1, x1, y2, z1, argb, width, seeThrough);
		rel(x2, y1, z1, x2, y2, z1, argb, width, seeThrough);
		rel(x2, y1, z2, x2, y2, z2, argb, width, seeThrough);
		rel(x1, y1, z2, x1, y2, z2, argb, width, seeThrough);
	}

	public void line(Vec3 from, Vec3 to, int argb, float width, boolean seeThrough) {
		if ((argb >>> 24) == 0) {
			return;
		}
		rel((float) (from.x - camera.x), (float) (from.y - camera.y), (float) (from.z - camera.z),
			(float) (to.x - camera.x), (float) (to.y - camera.y), (float) (to.z - camera.z), argb, width, seeThrough);
	}

	/** Standardbreite der Tracer in Pixeln. */
	public static final float TRACER_WIDTH = 1f;
	/** Deckkraft der Tracer von Spielern, Block- und Struktur-Suche: leicht durchsichtig. */
	public static final int TRACER_ALPHA = 0xB4;

	/** Linie von der Bildschirmmitte zu einem Punkt in der Welt. */
	public void tracer(Vec3 target, int argb, float width) {
		if ((argb >>> 24) == 0) {
			return;
		}
		float d = 1.5f;
		rel(lookX * d, lookY * d, lookZ * d, (float) (target.x - camera.x), (float) (target.y - camera.y),
			(float) (target.z - camera.z), argb, width, true);
	}

	/** Linie vom unteren Bildschirmrand, also dort, wo in der Ego-Sicht die Füße wären. */
	public void tracerFromBottom(Vec3 target, int argb, float width) {
		if ((argb >>> 24) == 0) {
			return;
		}
		// Vektor nach oben in Bildschirmrichtung: Blickrichtung um 90 Grad gekippt
		float flat = Math.max(1.0E-4f, Mth.sqrt(lookX * lookX + lookZ * lookZ));
		float upX = -lookX / flat * lookY;
		float upY = flat;
		float upZ = -lookZ / flat * lookY;
		float d = 1.5f;
		float down = d * Projection.tanHalfFov();
		rel(lookX * d - upX * down, lookY * d - upY * down, lookZ * d - upZ * down, (float) (target.x - camera.x),
			(float) (target.y - camera.y), (float) (target.z - camera.z), argb, width, true);
	}

	/** Dünne Linie vom Fadenkreuz im einheitlichen Stil der Such-Module. */
	public void tracer(Vec3 target, int rgb) {
		tracer(target, (TRACER_ALPHA << 24) | (rgb & 0xFFFFFF), TRACER_WIDTH);
	}

	/** Abstand vor der Kamera, ab dem Linien gezeichnet werden. */
	private static final float NEAR = 0.06f;

	/**
	 * Schneidet den Teil hinter der Kamera ab. Ohne das verzerrt der Shader Linien, die neben oder hinter dem Spieler
	 * beginnen.
	 */
	private void rel(float x1, float y1, float z1, float x2, float y2, float z2, int argb, float width,
		boolean seeThrough) {
		float depth1 = x1 * lookX + y1 * lookY + z1 * lookZ;
		float depth2 = x2 * lookX + y2 * lookY + z2 * lookZ;
		if (depth1 < NEAR && depth2 < NEAR) {
			return;
		}
		if (depth1 < NEAR) {
			float t = (NEAR - depth1) / (depth2 - depth1);
			x1 += (x2 - x1) * t;
			y1 += (y2 - y1) * t;
			z1 += (z2 - z1) * t;
		} else if (depth2 < NEAR) {
			float t = (NEAR - depth2) / (depth1 - depth2);
			x2 += (x1 - x2) * t;
			y2 += (y1 - y2) * t;
			z2 += (z1 - z2) * t;
		}
		// Immer von nah nach fern: Der Shader rechnet mit Punkten in Linienrichtung, die vor der Kamera liegen müssen
		if (depth2 < depth1) {
			lines.add(new Line(x2, y2, z2, x1, y1, z1, argb, width, seeThrough));
		} else {
			lines.add(new Line(x1, y1, z1, x2, y2, z2, argb, width, seeThrough));
		}
	}

	public void flush() {
		drawFills(true);
		drawFills(false);
		drawLines(true);
		drawLines(false);
		fills.clear();
		lines.clear();
	}

	private void drawFills(boolean seeThrough) {
		RenderType type = PhantomRenderTypes.quads(seeThrough);
		VertexConsumer buffer = null;
		PoseStack.Pose pose = poseStack.last();
		for (Fill fill : fills) {
			if (fill.seeThrough() != seeThrough) {
				continue;
			}
			if (buffer == null) {
				buffer = bufferSource.getBuffer(type);
			}
			quadsForBox(pose, buffer, fill.box(), fill.color());
		}
		if (buffer != null) {
			bufferSource.endBatch(type);
		}
	}

	private void drawLines(boolean seeThrough) {
		RenderType type = PhantomRenderTypes.lines(seeThrough);
		VertexConsumer buffer = null;
		PoseStack.Pose pose = poseStack.last();
		for (Line l : lines) {
			if (l.seeThrough() != seeThrough) {
				continue;
			}
			if (buffer == null) {
				buffer = bufferSource.getBuffer(type);
			}
			float nx = l.x2() - l.x1();
			float ny = l.y2() - l.y1();
			float nz = l.z2() - l.z1();
			float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
			if (len < 1.0E-5f) {
				continue;
			}
			nx /= len;
			ny /= len;
			nz /= len;
			buffer.addVertex(pose, l.x1(), l.y1(), l.z1()).setColor(l.color()).setNormal(pose, nx, ny, nz)
				.setLineWidth(l.width());
			buffer.addVertex(pose, l.x2(), l.y2(), l.z2()).setColor(l.color()).setNormal(pose, nx, ny, nz)
				.setLineWidth(l.width());
		}
		if (buffer != null) {
			bufferSource.endBatch(type);
		}
	}

	private static void quadsForBox(PoseStack.Pose pose, VertexConsumer b, AABB box, int c) {
		float x1 = (float) box.minX, y1 = (float) box.minY, z1 = (float) box.minZ;
		float x2 = (float) box.maxX, y2 = (float) box.maxY, z2 = (float) box.maxZ;

		// unten
		b.addVertex(pose, x1, y1, z1).setColor(c);
		b.addVertex(pose, x2, y1, z1).setColor(c);
		b.addVertex(pose, x2, y1, z2).setColor(c);
		b.addVertex(pose, x1, y1, z2).setColor(c);
		// oben
		b.addVertex(pose, x1, y2, z1).setColor(c);
		b.addVertex(pose, x1, y2, z2).setColor(c);
		b.addVertex(pose, x2, y2, z2).setColor(c);
		b.addVertex(pose, x2, y2, z1).setColor(c);
		// Norden
		b.addVertex(pose, x1, y1, z1).setColor(c);
		b.addVertex(pose, x1, y2, z1).setColor(c);
		b.addVertex(pose, x2, y2, z1).setColor(c);
		b.addVertex(pose, x2, y1, z1).setColor(c);
		// Osten
		b.addVertex(pose, x2, y1, z1).setColor(c);
		b.addVertex(pose, x2, y2, z1).setColor(c);
		b.addVertex(pose, x2, y2, z2).setColor(c);
		b.addVertex(pose, x2, y1, z2).setColor(c);
		// Süden
		b.addVertex(pose, x1, y1, z2).setColor(c);
		b.addVertex(pose, x2, y1, z2).setColor(c);
		b.addVertex(pose, x2, y2, z2).setColor(c);
		b.addVertex(pose, x1, y2, z2).setColor(c);
		// Westen
		b.addVertex(pose, x1, y1, z1).setColor(c);
		b.addVertex(pose, x1, y1, z2).setColor(c);
		b.addVertex(pose, x1, y2, z2).setColor(c);
		b.addVertex(pose, x1, y2, z1).setColor(c);
	}
}
