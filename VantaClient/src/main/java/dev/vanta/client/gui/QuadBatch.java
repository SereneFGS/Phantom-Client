package dev.vanta.client.gui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3x2f;

import dev.vanta.client.VantaClient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Viele Rechtecke als ein einziges GUI-Element. Minecraft vergleicht jedes neue Element mit allen vorhandenen, hunderte
 * einzelne Rechtecke (ESP-Rahmen, Schilder) kosten deshalb sehr viel Zeit. Texte kommen am Ende über die Flächen.
 *
 * Die Objekte werden von Bild zu Bild wiederverwendet: {@link #begin} holen, füllen, {@link #end} aufrufen.
 */
public final class QuadBatch implements GuiElementRenderState {
	private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(VantaClient.MOD_ID, "textures/gui/round.png");
	private static final List<QuadBatch> POOL = new ArrayList<>();
	private static int used;

	private float[] pos = new float[8 * 64];
	private int[] color = new int[64];
	private int size;
	private TextureSetup texture;
	private ScreenRectangle bounds;

	private String[] text = new String[32];
	/** x, y und Skalierung. */
	private float[] textPos = new float[3 * 32];
	private int[] textColor = new int[32];
	private boolean[] textShadow = new boolean[32];
	private int texts;

	private QuadBatch() {
	}

	/** Zu Beginn jedes Bildes: alle Objekte sind wieder frei. */
	public static void newFrame() {
		used = 0;
	}

	public static QuadBatch begin() {
		if (used == POOL.size()) {
			POOL.add(new QuadBatch());
		}
		QuadBatch batch = POOL.get(used++);
		batch.size = 0;
		batch.texts = 0;
		return batch;
	}

	private void quad(float x1, float y1, float x2, float y2, float u1, float v1, float u2, float v2, int argb) {
		if (size == color.length) {
			pos = Arrays.copyOf(pos, pos.length * 2);
			color = Arrays.copyOf(color, size * 2);
		}
		int i = size * 8;
		pos[i] = x1;
		pos[i + 1] = y1;
		pos[i + 2] = x2;
		pos[i + 3] = y2;
		pos[i + 4] = u1;
		pos[i + 5] = v1;
		pos[i + 6] = u2;
		pos[i + 7] = v2;
		color[size++] = argb;
	}

	public void fill(float x1, float y1, float x2, float y2, int argb) {
		if (x2 > x1 && y2 > y1 && (argb >>> 24) != 0) {
			quad(x1, y1, x2, y2, 0.5f, 0.5f, 0.5f, 0.5f, argb); // die Mitte des Kreises in der Textur ist voll deckend
		}
	}

	/** Rahmen mit einem Pixel Breite. */
	public void frame(float x1, float y1, float x2, float y2, int argb) {
		fill(x1, y1, x2, y1 + 1, argb);
		fill(x1, y2 - 1, x2, y2, argb);
		fill(x1, y1 + 1, x1 + 1, y2 - 1, argb);
		fill(x2 - 1, y1 + 1, x2, y2 - 1, argb);
	}

	/** Rechteck mit runden Ecken. */
	public void round(float x1, float y1, float x2, float y2, float r, int argb) {
		if (x2 <= x1 || y2 <= y1 || (argb >>> 24) == 0) {
			return;
		}
		r = Math.min(r, Math.min(x2 - x1, y2 - y1) / 2f);
		quad(x1, y1, x1 + r, y1 + r, 0f, 0f, 0.5f, 0.5f, argb);
		quad(x2 - r, y1, x2, y1 + r, 0.5f, 0f, 1f, 0.5f, argb);
		quad(x1, y2 - r, x1 + r, y2, 0f, 0.5f, 0.5f, 1f, argb);
		quad(x2 - r, y2 - r, x2, y2, 0.5f, 0.5f, 1f, 1f, argb);
		fill(x1 + r, y1, x2 - r, y1 + r, argb);
		fill(x1 + r, y2 - r, x2 - r, y2, argb);
		fill(x1, y1 + r, x2, y2 - r, argb);
	}

	public void text(String value, float x, float y, float scale, int argb) {
		text(value, x, y, scale, argb, true);
	}

	public void text(String value, float x, float y, float scale, int argb, boolean shadow) {
		if (value.isEmpty()) {
			return;
		}
		if (texts == text.length) {
			text = Arrays.copyOf(text, texts * 2);
			textPos = Arrays.copyOf(textPos, texts * 6);
			textColor = Arrays.copyOf(textColor, texts * 2);
			textShadow = Arrays.copyOf(textShadow, texts * 2);
		}
		text[texts] = value;
		textPos[texts * 3] = x;
		textPos[texts * 3 + 1] = y;
		textPos[texts * 3 + 2] = scale;
		textShadow[texts] = shadow;
		textColor[texts++] = argb;
	}

	/** Schild in der Welt: farbiger Punkt, Name, Zusatz in Grau. (centerX, bottom) ist die Mitte der Unterkante. */
	public void label(LabelText label, float centerX, float bottom, float scale, int rgb) {
		float w = label.width() * scale;
		float x = centerX - w / 2f;
		round(x, bottom - 13 * scale, x + w, bottom, 3 * scale, Theme.HUD_BOX);
		round(x + 4 * scale, bottom - 9 * scale, x + 9 * scale, bottom - 4 * scale, 2 * scale, 0xFF000000 | rgb);
		text(label.name(), x + 12 * scale, bottom - 10 * scale, scale, Theme.TEXT);
		text(label.extra(), x + (16 + label.nameWidth()) * scale, bottom - 10 * scale, scale, Theme.TEXT_DIM);
	}

	/** Übergibt alles an Minecraft: erst die Flächen, darüber die Texte. */
	public void end(GuiGraphicsExtractor g) {
		if (size > 0) {
			applyPose(g.pose());
			AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(TEXTURE);
			texture = TextureSetup.singleTexture(t.getTextureView(), t.getSampler());
			bounds = new ScreenRectangle(0, 0, g.guiWidth(), g.guiHeight());
			g.guiRenderState.addGuiElement(this);
		}
		for (int i = 0; i < texts; i++) {
			Font font = ClientFont.get(textPos[i * 3 + 2]);
			g.pose().pushMatrix();
			g.pose().translate(textPos[i * 3], textPos[i * 3 + 1]);
			g.pose().scale(textPos[i * 3 + 2]);
			g.text(font, text[i], 0, 0, textColor[i], textShadow[i]);
			g.pose().popMatrix();
			text[i] = null;
		}
	}

	/**
	 * Die Flächen gehen ohne Matrix an Minecraft. Verschiebung und Skalierung (z. B. "Größe" eines HUD-Elements) werden
	 * deshalb hier einmal in die Koordinaten eingerechnet. Drehungen kommen im HUD nicht vor.
	 */
	private void applyPose(Matrix3x2f m) {
		if (m.m00() == 1f && m.m11() == 1f && m.m20() == 0f && m.m21() == 0f) {
			return;
		}
		for (int n = 0; n < size; n++) {
			int i = n * 8;
			pos[i] = pos[i] * m.m00() + m.m20();
			pos[i + 1] = pos[i + 1] * m.m11() + m.m21();
			pos[i + 2] = pos[i + 2] * m.m00() + m.m20();
			pos[i + 3] = pos[i + 3] * m.m11() + m.m21();
		}
	}

	@Override
	public void buildVertices(VertexConsumer consumer) {
		for (int n = 0; n < size; n++) {
			int i = n * 8;
			int c = color[n];
			consumer.addVertex(pos[i], pos[i + 1], 0f).setUv(pos[i + 4], pos[i + 5]).setColor(c);
			consumer.addVertex(pos[i], pos[i + 3], 0f).setUv(pos[i + 4], pos[i + 7]).setColor(c);
			consumer.addVertex(pos[i + 2], pos[i + 3], 0f).setUv(pos[i + 6], pos[i + 7]).setColor(c);
			consumer.addVertex(pos[i + 2], pos[i + 1], 0f).setUv(pos[i + 6], pos[i + 5]).setColor(c);
		}
	}

	@Override
	public RenderPipeline pipeline() {
		return RenderPipelines.GUI_TEXTURED;
	}

	@Override
	public TextureSetup textureSetup() {
		return texture;
	}

	@Override
	public ScreenRectangle scissorArea() {
		return null;
	}

	@Override
	public ScreenRectangle bounds() {
		return bounds;
	}
}
