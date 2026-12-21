package dev.vanta.client.gui;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import com.mojang.blaze3d.font.GlyphInfo;

import dev.vanta.client.VantaClient;
import dev.vanta.client.mixin.FontAccessor;
import dev.vanta.client.module.Modules;

/**
 * Schrift für Menüs und HUD: Poppins oder die von Minecraft (ClickGUI → Schrift).
 *
 * Scharf ist Poppins nur, wenn ein Pixel der Buchstaben genau ein Pixel auf dem Bildschirm ist. Deshalb gibt es für
 * jede GUI-Größe eine eigene Datei (modern_1.json bis modern_16.json), die Zahl ist die Vergrößerung.
 */
public final class ClientFont {
	private ClientFont() {
	}

	private static final int SIZES = 16;

	private static Font minecraft;
	/** Index 0 folgt der GUI-Größe, die anderen haben eine feste Größe. */
	private static final Font[] fonts = new Font[SIZES + 1];

	public static Font get() {
		return font(0);
	}

	/** Poppins, auch wenn für den Rest Minecrafts Schrift eingestellt ist. */
	public static Font modern() {
		return modern(0);
	}

	/** Für Text, der mit {@code pose().scale(scale)} gezeichnet wird. */
	public static Font get(float scale) {
		return font(Mth.clamp(Math.round(Minecraft.getInstance().getWindow().getGuiScale() * scale), 1, SIZES));
	}

	/** Größe von {@link #get()}. Ändert sie sich, ändern sich auch die Textbreiten ein wenig. */
	public static int size() {
		return Mth.clamp(Minecraft.getInstance().getWindow().getGuiScale(), 1, SIZES);
	}

	private static Font font(int size) {
		if (Modules.CLICK_GUI == null || !Modules.CLICK_GUI.font.is("Modern")) {
			return Minecraft.getInstance().font;
		}
		return modern(size);
	}

	private static Font modern(int size) {
		Font current = Minecraft.getInstance().font;
		if (minecraft != current) {
			minecraft = current;
			Font.Provider parent = ((FontAccessor) current).vanta$provider();
			ModernGlyphs[] glyphs = new ModernGlyphs[SIZES + 1];
			for (int i = 0; i <= SIZES; i++) {
				fonts[i] = new Font(new ModernProvider(parent, glyphs, i));
			}
		}
		return fonts[size];
	}

	/** Ersetzt nur die Standardschrift. */
	private record ModernProvider(Font.Provider parent, ModernGlyphs[] glyphs, int fixedSize) implements Font.Provider {
		@Override
		public GlyphSource glyphs(FontDescription font) {
			if (!font.equals(FontDescription.DEFAULT)) {
				return parent.glyphs(font);
			}
			int size = fixedSize == 0 ? size() : fixedSize;
			ModernGlyphs known = glyphs[size];
			FontDescription description = known != null ? known.description : new FontDescription.Resource(
				Identifier.fromNamespaceAndPath(VantaClient.MOD_ID, "modern_" + size));
			GlyphSource poppins = parent.glyphs(description);
			GlyphSource fallback = parent.glyphs(font);
			// Nach dem Neuladen der Ressourcen sind die alten Buchstaben ungültig
			if (known == null || known.poppins != poppins || known.fallback != fallback) {
				known = new ModernGlyphs(description, poppins, fallback, Math.max(1, size / 2) / (float) size);
				glyphs[size] = known;
			}
			return known;
		}

		@Override
		public EffectGlyph effect() {
			return parent.effect();
		}
	}

	/** Buchstaben einer Größe. Zeichen, die Poppins nicht kennt, kommen von Minecraft. */
	private static final class ModernGlyphs implements GlyphSource {
		private final FontDescription description;
		private final GlyphSource poppins;
		private final GlyphSource fallback;
		private final float shadow;
		private final Int2ObjectOpenHashMap<BakedGlyph> cache = new Int2ObjectOpenHashMap<>();

		private ModernGlyphs(FontDescription description, GlyphSource poppins, GlyphSource fallback, float shadow) {
			this.description = description;
			this.poppins = poppins;
			this.fallback = fallback;
			this.shadow = shadow;
		}

		@Override
		public BakedGlyph getGlyph(int codepoint) {
			BakedGlyph glyph = cache.get(codepoint);
			if (glyph == null) {
				BakedGlyph own = poppins.getGlyph(codepoint);
				glyph = own.info() == SpecialGlyphs.MISSING ? fallback.getGlyph(codepoint) : new SoftShadow(own, shadow);
				cache.put(codepoint, glyph);
			}
			return glyph;
		}

		@Override
		public BakedGlyph getRandomGlyph(RandomSource random, int width) {
			return fallback.getRandomGlyph(random, width);
		}
	}

	/** Minecrafts Schatten liegt einen ganzen GUI-Pixel daneben. Bei dünnen Buchstaben sieht das doppelt aus. */
	private record SoftShadow(BakedGlyph glyph, float offset) implements BakedGlyph {
		@Override
		public GlyphInfo info() {
			return glyph.info();
		}

		@Override
		public TextRenderable.Styled createGlyph(float x, float y, int color, int shadowColor, Style style, float boldOffset,
			float shadowOffset) {
			return glyph.createGlyph(x, y, color, shadowColor, style, boldOffset, offset);
		}
	}
}
