package dev.vanta.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import dev.vanta.client.modules.client.Performance;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4fc;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * Sammelt Boxen und Linien eines Bildes und zeichnet sie in einem Durchgang. Alle Koordinaten sind Weltkoordinaten.
 * Boxen außerhalb des Sichtfelds fallen gleich weg. Die Daten liegen in Feldern, die von Bild zu Bild wiederverwendet
 * werden, damit beim Zeichnen kein Müll entsteht.
 */
public final class Render3D {
	/** Eine Art von Formen: Koordinaten, Farben und Linienbreiten hintereinander. */
	private static final class Batch {
		private static final int START = 64;

		float[] pos = new float[6 * START];
		int[] color = new int[START];
		float[] width = new float[START];
		int size;

		void add(float x1, float y1, float z1, float x2, float y2, float z2, int argb, float w) {
			if (size == color.length) {
				pos = Arrays.copyOf(pos, pos.length * 2);
				color = Arrays.copyOf(color, size * 2);
				width = Arrays.copyOf(width, size * 2);
			}
			int i = size * 6;
			pos[i] = x1;
			pos[i + 1] = y1;
			pos[i + 2] = z1;
			pos[i + 3] = x2;
			pos[i + 4] = y2;
			pos[i + 5] = z2;
			color[size] = argb;
			width[size++] = w;
		}

		void clear() {
			if (color.length > 16384 && size < color.length / 8) {
				// Nach einer Spitze wieder Speicher freigeben
				pos = new float[6 * START];
				color = new int[START];
				width = new float[START];
			}
			size = 0;
		}
	}

	// Index 0: mit Tiefentest, 1: durch Wände
	private final Batch[] fills = {new Batch(), new Batch()};
	private final Batch[] outlines = {new Batch(), new Batch()};
	private final Batch[] lines = {new Batch(), new Batch()};

	private PoseStack.Pose pose;
	private boolean plainPose;
	private final Vector3f corner = new Vector3f();
	private final Vector3f normal = new Vector3f();
	private MultiBufferSource.BufferSource bufferSource;
	private Vec3 camera = Vec3.ZERO;
	private double camX;
	private double camY;
	private double camZ;
	/** Blickrichtung der Kamera, dazu rechts und oben. */
	private float lookX;
	private float lookY;
	private float lookZ;
	private float rightX;
	private float rightZ;
	private float upX;
	private float upY;
	private float upZ;
	/** Tangens der halben Sichtwinkel, und wie weit eine Kugel an den schrägen Seitenflächen übersteht. */
	private float tanX;
	private float tanY;
	private float slantX;
	private float slantY;
	private float partialTicks;

	/** Beginnt ein neues Bild. */
	public void begin(PoseStack poseStack, MultiBufferSource.BufferSource bufferSource, Vec3 camera, float cameraYaw,
		float cameraPitch, float partialTicks) {
		this.pose = poseStack.last();
		this.plainPose = (pose.pose().properties() & Matrix4fc.PROPERTY_IDENTITY) != 0;
		this.bufferSource = bufferSource;
		this.camera = camera;
		this.camX = camera.x;
		this.camY = camera.y;
		this.camZ = camera.z;
		this.partialTicks = partialTicks;
		float yaw = cameraYaw * Mth.DEG_TO_RAD;
		float pitch = cameraPitch * Mth.DEG_TO_RAD;
		float sinYaw = Mth.sin(yaw);
		float cosYaw = Mth.cos(yaw);
		float sinPitch = Mth.sin(pitch);
		float cosPitch = Mth.cos(pitch);
		lookX = -sinYaw * cosPitch;
		lookY = -sinPitch;
		lookZ = cosYaw * cosPitch;
		rightX = -cosYaw;
		rightZ = -sinYaw;
		upX = -sinYaw * sinPitch;
		upY = cosPitch;
		upZ = cosYaw * sinPitch;
		var window = Minecraft.getInstance().getWindow();
		// Etwas breiter als das echte Sichtfeld: Beim Laufen und bei Treffern wackelt die Kamera
		tanY = Projection.tanHalfFov() * 1.15f;
		tanX = tanY * Math.max(1, window.getWidth()) / Math.max(1, window.getHeight());
		slantX = Mth.sqrt(1f + tanX * tanX);
		slantY = Mth.sqrt(1f + tanY * tanY);
	}

	public float partialTicks() {
		return partialTicks;
	}

	public Vec3 camera() {
		return camera;
	}

	/** Liegt die Kugel um diesen Punkt (Weltkoordinaten) wenigstens teilweise im Sichtfeld? */
	public boolean isVisible(double x, double y, double z, float radius) {
		float dx = (float) (x - camX);
		float dy = (float) (y - camY);
		float dz = (float) (z - camZ);
		float depth = dx * lookX + dy * lookY + dz * lookZ;
		if (depth < -radius) {
			return false;
		}
		float side = Math.abs(dx * rightX + dz * rightZ);
		if (side - depth * tanX > radius * slantX) {
			return false;
		}
		float height = Math.abs(dx * upX + dy * upY + dz * upZ);
		return height - depth * tanY <= radius * slantY;
	}

	public boolean isVisible(AABB box) {
		double x = box.maxX - box.minX;
		double y = box.maxY - box.minY;
		double z = box.maxZ - box.minZ;
		float radius = (float) (Math.sqrt(x * x + y * y + z * z) * 0.5);
		return isVisible(box.minX + x * 0.5, box.minY + y * 0.5, box.minZ + z * 0.5, radius);
	}

	private void addBox(Batch batch, AABB box, int argb, float width) {
		batch.add((float) (box.minX - camX), (float) (box.minY - camY), (float) (box.minZ - camZ),
			(float) (box.maxX - camX), (float) (box.maxY - camY), (float) (box.maxZ - camZ), argb, width);
	}

	/** Gefüllte Box mit Umriss. Deckkraft 0 lässt den jeweiligen Teil weg. */
	public void box(AABB box, int fill, int outline, float width, boolean seeThrough) {
		if (!isVisible(box)) {
			return;
		}
		int i = seeThrough ? 1 : 0;
		if ((fill >>> 24) != 0) {
			addBox(fills[i], box, fill, 0f);
		}
		if ((outline >>> 24) != 0) {
			addBox(outlines[i], box, outline, width);
		}
	}

	public void fillBox(AABB box, int argb, boolean seeThrough) {
		box(box, argb, 0, 0f, seeThrough);
	}

	public void outlineBox(AABB box, int argb, float width, boolean seeThrough) {
		box(box, 0, argb, width, seeThrough);
	}

	public void line(Vec3 from, Vec3 to, int argb, float width, boolean seeThrough) {
		if ((argb >>> 24) == 0) {
			return;
		}
		rel((float) (from.x - camX), (float) (from.y - camY), (float) (from.z - camZ), (float) (to.x - camX),
			(float) (to.y - camY), (float) (to.z - camZ), argb, width, seeThrough);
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
		tracer(target, lookX, lookY, lookZ, argb, width);
	}

	/**
	 * Bis zu diesem Abstand vor der Kamera werden Linien durch Wände gezeichnet. Was weiter weg ist, rückt entlang
	 * seiner Blickrichtung heran und liegt damit auf dem Bildschirm an derselben Stelle.
	 */
	private static final float FAR = 48f;
	/** Abstand des Linienanfangs bei Zielen, die näher als das sind. */
	private static final float TRACER_START = 1.5f;

	/**
	 * Beide Enden kommen in dieselbe Ebene vor der Kamera. Minecraft speichert die Richtung einer Linie nur auf etwa
	 * 1 % genau. Läuft sie weit in die Tiefe, verdreht dieser Fehler ihr fernes Ende, und sie wird dort unsichtbar dünn
	 * (ab etwa 70 Blöcken deutlich). In einer Ebene passiert das nicht, und die Sichtweite schneidet auch nichts ab.
	 *
	 * @param sx Strahl durch den Anfang der Linie auf dem Bildschirm, mit Tiefe 1
	 */
	private void tracer(Vec3 target, float sx, float sy, float sz, int argb, float width) {
		float x = (float) (target.x - camX);
		float y = (float) (target.y - camY);
		float z = (float) (target.z - camZ);
		float depth = x * lookX + y * lookY + z * lookZ;
		if (depth < TRACER_START) {
			rel(sx * TRACER_START, sy * TRACER_START, sz * TRACER_START, x, y, z, argb, width, true);
			return;
		}
		float d = Math.min(depth, FAR);
		float k = d / depth;
		rel(sx * d, sy * d, sz * d, x * k, y * k, z * k, argb, width, true);
	}

	/** Linie vom unteren Bildschirmrand, also dort, wo in der Ego-Sicht die Füße wären. */
	public void tracerFromBottom(Vec3 target, int argb, float width) {
		if ((argb >>> 24) == 0) {
			return;
		}
		float down = Projection.tanHalfFov();
		tracer(target, lookX - upX * down, lookY - upY * down, lookZ - upZ * down, argb, width);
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
		if (seeThrough) {
			// Ohne Tiefentest zählt nur die Stelle auf dem Bildschirm
			if (depth1 > FAR) {
				float k = FAR / depth1;
				x1 *= k;
				y1 *= k;
				z1 *= k;
			}
			if (depth2 > FAR) {
				float k = FAR / depth2;
				x2 *= k;
				y2 *= k;
				z2 *= k;
			}
		}
		// Immer von nah nach fern: Der Shader rechnet mit Punkten in Linienrichtung, die vor der Kamera liegen müssen
		Batch batch = lines[seeThrough ? 1 : 0];
		if (depth2 < depth1) {
			batch.add(x2, y2, z2, x1, y1, z1, argb, width);
		} else {
			batch.add(x1, y1, z1, x2, y2, z2, argb, width);
		}
	}

	/** Zeichnet alles Gesammelte, je ein Durchgang pro Art. */
	public void flush() {
		for (int i = 1; i >= 0; i--) {
			drawFills(fills[i], VantaRenderTypes.quads(i == 1));
		}
		for (int i = 1; i >= 0; i--) {
			clipNearOutlines(outlines[i], i == 1);
			drawLines(outlines[i], lines[i], VantaRenderTypes.lines(i == 1));
		}
		for (int i = 0; i < 2; i++) {
			fills[i].clear();
			outlines[i].clear();
			lines[i].clear();
		}
		bufferSource = null;
		pose = null;
	}

	/** Umrisse, die bis hinter die Kamera reichen, werden in einzelne, abgeschnittene Linien zerlegt. */
	private void clipNearOutlines(Batch batch, boolean seeThrough) {
		float[] p = batch.pos;
		for (int n = 0; n < batch.size; n++) {
			int i = n * 6;
			float nearest = p[lookX >= 0 ? i : i + 3] * lookX + p[lookY >= 0 ? i + 1 : i + 4] * lookY
				+ p[lookZ >= 0 ? i + 2 : i + 5] * lookZ;
			if (nearest >= NEAR) {
				continue;
			}
			float x1 = p[i];
			float y1 = p[i + 1];
			float z1 = p[i + 2];
			float x2 = p[i + 3];
			float y2 = p[i + 4];
			float z2 = p[i + 5];
			int c = batch.color[n];
			float w = batch.width[n];
			for (int k = 0; k < 4; k++) {
				float x = (k & 1) == 0 ? x1 : x2;
				float y = (k & 2) == 0 ? y1 : y2;
				float z = (k & 2) == 0 ? z1 : z2;
				float y0 = (k & 1) == 0 ? y1 : y2;
				rel(x1, y0, z, x2, y0, z, c, w, seeThrough);
				rel(x, y1, z, x, y2, z, c, w, seeThrough);
				rel(x, y, z1, x, y, z2, c, w, seeThrough);
			}
			batch.color[n] = 0; // erledigt
		}
	}

	/** Wie addVertex(pose, ...), legt aber nicht für jeden Eckpunkt ein neues Objekt an. */
	private VertexConsumer moved(VertexConsumer b, float x, float y, float z) {
		pose.pose().transformPosition(x, y, z, corner);
		return b.addVertex(corner.x, corner.y, corner.z);
	}

	private void vertex(VertexConsumer b, float x, float y, float z, int color) {
		if (plainPose) {
			b.addVertex(x, y, z).setColor(color);
		} else {
			moved(b, x, y, z).setColor(color);
		}
	}

	private void line(VertexConsumer b, float x1, float y1, float z1, float x2, float y2, float z2, float nx, float ny,
		float nz, int color, float width) {
		if (plainPose) {
			b.addVertex(x1, y1, z1).setColor(color).setNormal(nx, ny, nz).setLineWidth(width);
			b.addVertex(x2, y2, z2).setColor(color).setNormal(nx, ny, nz).setLineWidth(width);
		} else {
			pose.transformNormal(nx, ny, nz, normal);
			moved(b, x1, y1, z1).setColor(color).setNormal(normal.x, normal.y, normal.z).setLineWidth(width);
			moved(b, x2, y2, z2).setColor(color).setNormal(normal.x, normal.y, normal.z).setLineWidth(width);
		}
	}

	private void drawLines(Batch boxes, Batch single, RenderType type) {
		if (boxes.size == 0 && single.size == 0) {
			return;
		}
		VertexConsumer b = bufferSource.getBuffer(type);
		// Kanten laufen parallel zu den Achsen. Welches Ende näher liegt, entscheidet nur die Blickrichtung
		boolean fx = lookX >= 0;
		boolean fy = lookY >= 0;
		boolean fz = lookZ >= 0;
		float nx = fx ? 1f : -1f;
		float ny = fy ? 1f : -1f;
		float nz = fz ? 1f : -1f;
		float[] p = boxes.pos;
		for (int n = 0; n < boxes.size; n++) {
			int c = boxes.color[n];
			if (c == 0) {
				continue;
			}
			float w = boxes.width[n];
			int i = n * 6;
			float ax = p[fx ? i : i + 3];
			float bx = p[fx ? i + 3 : i];
			float ay = p[fy ? i + 1 : i + 4];
			float by = p[fy ? i + 4 : i + 1];
			float az = p[fz ? i + 2 : i + 5];
			float bz = p[fz ? i + 5 : i + 2];
			line(b, ax, ay, az, bx, ay, az, nx, 0, 0, c, w);
			line(b, ax, ay, bz, bx, ay, bz, nx, 0, 0, c, w);
			line(b, ax, by, az, bx, by, az, nx, 0, 0, c, w);
			line(b, ax, by, bz, bx, by, bz, nx, 0, 0, c, w);
			line(b, ax, ay, az, ax, by, az, 0, ny, 0, c, w);
			line(b, bx, ay, az, bx, by, az, 0, ny, 0, c, w);
			line(b, ax, ay, bz, ax, by, bz, 0, ny, 0, c, w);
			line(b, bx, ay, bz, bx, by, bz, 0, ny, 0, c, w);
			line(b, ax, ay, az, ax, ay, bz, 0, 0, nz, c, w);
			line(b, bx, ay, az, bx, ay, bz, 0, 0, nz, c, w);
			line(b, ax, by, az, ax, by, bz, 0, 0, nz, c, w);
			line(b, bx, by, az, bx, by, bz, 0, 0, nz, c, w);
		}
		p = single.pos;
		for (int n = 0; n < single.size; n++) {
			int i = n * 6;
			float dx = p[i + 3] - p[i];
			float dy = p[i + 4] - p[i + 1];
			float dz = p[i + 5] - p[i + 2];
			float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
			if (len >= 1.0E-5f) {
				line(b, p[i], p[i + 1], p[i + 2], p[i + 3], p[i + 4], p[i + 5], dx / len, dy / len, dz / len,
					single.color[n], single.width[n]);
			}
		}
		bufferSource.endBatch(type);
	}

	private void drawFills(Batch batch, RenderType type) {
		if (batch.size == 0) {
			return;
		}
		VertexConsumer b = bufferSource.getBuffer(type);
		boolean all = !Performance.reduced();
		float[] p = batch.pos;
		for (int n = 0; n < batch.size; n++) {
			int i = n * 6;
			int c = batch.color[n];
			float x1 = p[i];
			float y1 = p[i + 1];
			float z1 = p[i + 2];
			float x2 = p[i + 3];
			float y2 = p[i + 4];
			float z2 = p[i + 5];
			// Die Kamera liegt bei 0. Im FPS-Modus nur die Seiten zeichnen, die zu ihr zeigen
			boolean inside = x1 < 0 && x2 > 0 && y1 < 0 && y2 > 0 && z1 < 0 && z2 > 0;
			boolean every = all || inside;
			if (every || y1 > 0) {
				vertex(b, x1, y1, z1, c);
				vertex(b, x2, y1, z1, c);
				vertex(b, x2, y1, z2, c);
				vertex(b, x1, y1, z2, c);
			}
			if (every || y2 < 0) {
				vertex(b, x1, y2, z1, c);
				vertex(b, x1, y2, z2, c);
				vertex(b, x2, y2, z2, c);
				vertex(b, x2, y2, z1, c);
			}
			if (every || z1 > 0) {
				vertex(b, x1, y1, z1, c);
				vertex(b, x1, y2, z1, c);
				vertex(b, x2, y2, z1, c);
				vertex(b, x2, y1, z1, c);
			}
			if (every || x2 < 0) {
				vertex(b, x2, y1, z1, c);
				vertex(b, x2, y2, z1, c);
				vertex(b, x2, y2, z2, c);
				vertex(b, x2, y1, z2, c);
			}
			if (every || z2 < 0) {
				vertex(b, x1, y1, z2, c);
				vertex(b, x2, y1, z2, c);
				vertex(b, x2, y2, z2, c);
				vertex(b, x1, y2, z2, c);
			}
			if (every || x1 > 0) {
				vertex(b, x1, y1, z1, c);
				vertex(b, x1, y1, z2, c);
				vertex(b, x1, y2, z2, c);
				vertex(b, x1, y2, z1, c);
			}
		}
		bufferSource.endBatch(type);
	}
}
