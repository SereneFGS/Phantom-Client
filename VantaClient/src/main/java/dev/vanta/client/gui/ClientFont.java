package dev.vanta.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GlyphSource;
import net.minecraft.client.gui.font.glyphs.EffectGlyph;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

import dev.vanta.client.VantaClient;
import dev.vanta.client.mixin.FontAccessor;
import dev.vanta.client.module.Modules;

/** Schrift für Menüs und HUD: Poppins oder die von Minecraft (ClickGUI → Schrift). */
public final class ClientFont {
	private ClientFont() {
	}

	private static final FontDescription MODERN =
		new FontDescription.Resource(Identifier.fromNamespaceAndPath(VantaClient.MOD_ID, "modern"));

	private static Font source;
	private static Font modern;

	public static Font get() {
		Font minecraft = Minecraft.getInstance().font;
		if (Modules.CLICK_GUI == null || !Modules.CLICK_GUI.font.is("Modern")) {
			return minecraft;
		}
		if (source != minecraft) {
			source = minecraft;
			modern = new Font(new ModernProvider(((FontAccessor) minecraft).vanta$provider()));
		}
		return modern;
	}

	/** Ersetzt nur die Standardschrift. Zeichen, die Poppins nicht kennt, kommen weiter von Minecraft. */
	private record ModernProvider(Font.Provider parent) implements Font.Provider {
		@Override
		public GlyphSource glyphs(FontDescription font) {
			return parent.glyphs(font.equals(FontDescription.DEFAULT) ? MODERN : font);
		}

		@Override
		public EffectGlyph effect() {
			return parent.effect();
		}
	}
}
