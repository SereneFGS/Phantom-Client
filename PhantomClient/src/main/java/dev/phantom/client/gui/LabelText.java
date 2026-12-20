package dev.phantom.client.gui;

import net.minecraft.client.Minecraft;

/** Text eines Schildes samt Breiten. Gemessen wird nur neu, wenn sich der Text ändert. */
public final class LabelText {
	private String name = "";
	private String extra = "";
	private int nameWidth;
	private int extraWidth;
	private long distance = -1;

	public LabelText() {
	}

	public LabelText(String name) {
		set(name, "");
	}

	public LabelText set(String newName, String newExtra) {
		var font = Minecraft.getInstance().font;
		if (!newName.equals(name)) {
			name = newName;
			nameWidth = font.width(newName);
		}
		if (!newExtra.equals(extra)) {
			extra = newExtra;
			extraWidth = font.width(newExtra);
		}
		return this;
	}

	/** Setzt den Zusatz auf die Entfernung, z. B. "12m". */
	public LabelText distance(double meters) {
		long rounded = Math.round(meters);
		if (rounded != distance) {
			distance = rounded;
			set(name, rounded + "m");
		}
		return this;
	}

	public String name() {
		return name;
	}

	public String extra() {
		return extra;
	}

	public int nameWidth() {
		return nameWidth;
	}

	public int width() {
		return nameWidth + (extra.isEmpty() ? 0 : extraWidth + 4) + 16;
	}
}
