package dev.vanta.client.modules.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ServerData;

import dev.vanta.client.gui.ClientFont;
import dev.vanta.client.gui.Theme;
import dev.vanta.client.util.PopTracker;
import dev.vanta.client.util.Lang;

/** Infos zur aktuellen Sitzung: Spielzeit, Server, Tode, gelaufene Strecke, Totems. */
public class SessionInfo extends HudModule {
	private Object lastLevel;
	private long start;
	private int deaths;
	private boolean wasDead;
	private double distance;
	private double lastX;
	private double lastZ;
	private int popsAtStart;

	public SessionInfo() {
		super("SessionInfo", "Spielzeit, Server, Tode, gelaufene Strecke und Totems dieser Sitzung.", 0.0, 0.55);
	}

	private void reset() {
		start = System.currentTimeMillis();
		deaths = 0;
		wasDead = false;
		distance = 0;
		lastX = mc.player.getX();
		lastZ = mc.player.getZ();
		popsAtStart = PopTracker.ownPops();
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			lastLevel = null;
			return;
		}
		if (lastLevel == null) {
			lastLevel = mc.level;
			reset();
		} else if (lastLevel != mc.level) {
			// Dimensionswechsel: Zählung weiterlaufen lassen
			lastLevel = mc.level;
			lastX = mc.player.getX();
			lastZ = mc.player.getZ();
		}
		boolean dead = mc.player.isDeadOrDying();
		if (dead && !wasDead) {
			deaths++;
		}
		wasDead = dead;
		double dx = mc.player.getX() - lastX;
		double dz = mc.player.getZ() - lastZ;
		double step = Math.sqrt(dx * dx + dz * dz);
		if (step < 10) {
			distance += step;
		}
		lastX = mc.player.getX();
		lastZ = mc.player.getZ();
	}

	@Override
	protected void onDisable() {
		lastLevel = null;
	}

	private String serverName() {
		ServerData server = mc.getCurrentServer();
		if (server != null && server.ip != null) {
			return server.ip;
		}
		return Lang.tr("Einzelspieler");
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int x, int y, float partialTicks) {
		Font font = ClientFont.get();
		if (textDue()) {
			rows = buildRows();
			labelW = 0;
			valueW = 0;
			for (String[] row : rows) {
				labelW = Math.max(labelW, font.width(row[0]));
				valueW = Math.max(valueW, font.width(row[1]));
			}
		}
		int w = labelW + valueW + 18;
		int h = rows.size() * 11 + 6;
		panel(g, x + 2, y + 2, w, h);
		int ty = y + 6;
		for (String[] row : rows) {
			g.text(font, row[0], x + 7, ty, Theme.TEXT_DIM, shadow());
			g.text(font, row[1], x + 2 + w - 5 - font.width(row[1]), ty, textColor(), shadow());
			ty += 11;
		}
		width = w + 4;
		height = h + 4;
	}

	private List<String[]> rows = List.of();
	private int labelW;
	private int valueW;

	private List<String[]> buildRows() {
		long secs = lastLevel == null ? 0 : (System.currentTimeMillis() - start) / 1000;
		String time = String.format(Locale.ROOT, "%02d:%02d:%02d", secs / 3600, (secs / 60) % 60, secs % 60);
		String walked = distance >= 1000 ? String.format(Locale.ROOT, "%.2f km", distance / 1000.0)
			: Math.round(distance) + " m";
		List<String[]> rows = new ArrayList<>();
		rows.add(new String[] {Lang.tr("Spielzeit"), time});
		rows.add(new String[] {"Server", serverName()});
		rows.add(new String[] {Lang.tr("Tode"), Integer.toString(deaths)});
		rows.add(new String[] {Lang.tr("Gelaufen"), walked});
		rows.add(new String[] {"Totems", Integer.toString(Math.max(0, PopTracker.ownPops() - popsAtStart))});
		return rows;
	}
}
