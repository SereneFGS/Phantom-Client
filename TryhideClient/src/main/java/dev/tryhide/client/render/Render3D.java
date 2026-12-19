package dev.tryhide.client.render;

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
	private final float cameraYaw;
	private final float cameraPitch;
	private final float partialTicks;

	private final List<Fill> fills = new ArrayList<>();
	private final List<Line> lines = new ArrayList<>();

	public Render3D(PoseStack poseStack, MultiBufferSource.BufferSource bufferSource, Vec3 camera, float cameraYaw,
		float cameraPitch, float partialTicks) {
		this.poseStack = poseStack;
		this.bufferSource = bufferSource;
		this.camera = camera;
		this.cameraYaw = cameraYaw;
		this.cameraPitch = cameraPitch;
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

	/** Linie von der Bildschirmmitte zu einem Punkt in der Welt. */
	public void tracer(Vec3 target, int argb, float width) {
		if ((argb >>> 24) == 0) {
			return;
		}
		float yaw = cameraYaw * Mth.DEG_TO_RAD;
		float pitch = cameraPitch * Mth.DEG_TO_RAD;
		float lx = -Mth.sin(yaw) * Mth.cos(pitch);
		float ly = -Mth.sin(pitch);
		float lz = Mth.cos(yaw) * Mth.cos(pitch);
		float d = 1.5f;
		rel(lx * d, ly * d, lz * d, (float) (target.x - camera.x), (float) (target.y - camera.y),
			(float) (target.z - camera.z), argb, width, true);
	}

	private void rel(float x1, float y1, float z1, float x2, float y2, float z2, int argb, float width,
		boolean seeThrough) {
		lines.add(new Line(x1, y1, z1, x2, y2, z2, argb, width, seeThrough));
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
		RenderType type = TryhideRenderTypes.quads(seeThrough);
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
		RenderType type = TryhideRenderTypes.lines(seeThrough);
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
