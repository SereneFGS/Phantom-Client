package dev.vanta.client.modules.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.Level;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.util.ClickCounter;
import dev.vanta.client.util.Lang;

public class InfoHud extends HudModule {
	public final BoolSetting fps = add(new BoolSetting("FPS", "Bilder pro Sekunde.", true));
	public final BoolSetting ping = add(new BoolSetting("Ping", "Verzögerung zum Server.", true));
	public final BoolSetting cps = add(new BoolSetting("CPS", "Klicks pro Sekunde.", true));
	public final BoolSetting coords = add(new BoolSetting("Koordinaten", "Deine Position in der Welt.", true));
	public final BoolSetting nether = add(new BoolSetting("Nether-Koordinaten", "Umgerechnete Koordinaten.", false));
	public final BoolSetting facing = add(new BoolSetting("Richtung", "Himmelsrichtung.", true));
	public final BoolSetting speed = add(new BoolSetting("Tempo", "Geschwindigkeit in Blöcken pro Sekunde.", true));

	private double lastX;
	private double lastZ;
	private double bps;

	public InfoHud() {
		super("Info", "Zeigt FPS, Ping, CPS, Koordinaten und mehr.", 0.0, 0.98);
		setEnabledSilently(true);
	}

	/** Früher ein Schalter mit demselben Namen wie die Deckkraft aus dem HUD-Editor. Aus heißt jetzt 0 %. */
	@Override
	public void migrate(JsonObject settings) {
		if (settings.get(background.getName()) instanceof JsonPrimitive old && old.isBoolean()) {
			background.set(old.getAsBoolean() ? 100.0 : 0.0);
		}
	}

	@Override
	public void onTick() {
		LocalPlayer p = mc.player;
		if (p == null) {
			return;
		}
		double dx = p.getX() - lastX;
		double dz = p.getZ() - lastZ;
		lastX = p.getX();
		lastZ = p.getZ();
		double now = Math.sqrt(dx * dx + dz * dz) * 20.0;
		if (now > 200) {
			now = 0;
		}
		bps = bps * 0.6 + now * 0.4;
	}

	private String facingName(float yaw) {
		yaw = ((yaw % 360) + 360) % 360;
		if (yaw >= 315 || yaw < 45) {
			return Lang.tr("Süden (+Z)");
		}
		if (yaw < 135) {
			return Lang.tr("Westen (-X)");
		}
		if (yaw < 225) {
			return Lang.tr("Norden (-Z)");
		}
		return Lang.tr("Osten (+X)");
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = ClientFont.get();
		LocalPlayer p = mc.player;
		if (textDue()) {
			lines = buildLines(p);
			labelW = 0;
			valueW = 0;
			for (String[] l : lines) {
				labelW = Math.max(labelW, font.width(l[0]));
				valueW = Math.max(valueW, font.width(l[1]));
			}
		}
		if (lines.isEmpty()) {
			width = 10;
			height = 10;
			return;
		}

		int w = labelW + valueW + 16;
		int h = lines.size() * 10 + 6;
		int px = x + 2;
		int py = y + 2;

		panel(g, px, py, w, h);
		int ly = py + 4;
		for (String[] l : lines) {
			g.text(font, l[0], px + 5, ly, Theme.TEXT_DIM, shadow());
			g.text(font, l[1], px + 11 + labelW, ly, textColor(), shadow());
			ly += 10;
		}

		width = w + 4;
		height = h + 4;
	}

	private List<String[]> lines = List.of();
	private int labelW;
	private int valueW;

	private List<String[]> buildLines(LocalPlayer p) {
		List<String[]> lines = new ArrayList<>();
		if (fps.isOn()) {
			lines.add(new String[] {"FPS", Integer.toString(mc.getFps())});
		}
		if (ping.isOn()) {
			int latency = 0;
			if (mc.getConnection() != null) {
				PlayerInfo info = mc.getConnection().getPlayerInfo(p.getUUID());
				if (info != null) {
					latency = info.getLatency();
				}
			}
			lines.add(new String[] {"Ping", latency + " ms"});
		}
		if (cps.isOn()) {
			lines.add(new String[] {"CPS", ClickCounter.left() + " | " + ClickCounter.right()});
		}
		if (coords.isOn()) {
			lines.add(new String[] {"XYZ",
				String.format(Locale.ROOT, "%.0f / %.0f / %.0f", p.getX(), p.getY(), p.getZ())});
		}
		if (nether.isOn()) {
			boolean inNether = mc.level.dimension() == Level.NETHER;
			double f = inNether ? 8.0 : 1.0 / 8.0;
			lines.add(new String[] {inNether ? "Overworld" : "Nether",
				String.format(Locale.ROOT, "%.0f / %.0f", p.getX() * f, p.getZ() * f)});
		}
		if (facing.isOn()) {
			lines.add(new String[] {Lang.tr("Richtung"), facingName(p.getYRot())});
		}
		if (speed.isOn()) {
			lines.add(new String[] {Lang.tr("Tempo"), String.format(Locale.ROOT, "%.1f b/s", bps)});
		}
		return lines;
	}
}
