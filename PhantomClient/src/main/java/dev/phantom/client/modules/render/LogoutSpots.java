package dev.phantom.client.modules.render;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.gui.Draw;
import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.modules.combat.AntiBot;
import dev.phantom.client.render.Projection;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ColorSetting;
import dev.phantom.client.setting.NumberSetting;
import dev.phantom.client.util.Chat;

/**
 * Merkt sich, wo ein Spieler in deiner Nähe den Server verlassen hat.
 *
 * Verschwindet ein Spieler nur aus der Sichtweite, steht er weiter in der Tab-Liste. Ist er dagegen aus der Welt und aus
 * der Tab-Liste verschwunden, hat er sich ausgeloggt.
 */
public class LogoutSpots extends Module {
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
	/** So lange nach dem Verschwinden darf die Tab-Liste noch hinterherhinken. */
	private static final int GRACE_TICKS = 40;

	public final NumberSetting minutes = add(new NumberSetting("Anzeigedauer",
		"Nach so vielen Minuten verschwindet die Stelle. 0 = bleibt bis zum Verlassen des Servers.", 15, 0, 120, 5)
		.suffix(" min"));
	public final ColorSetting color = add(new ColorSetting("Farbe", "Farbe des Umrisses.", 0xFFFFB74D));
	public final NumberSetting scale = add(new NumberSetting("Schildgröße", "", 1.0, 0.5, 2.0, 0.1).suffix("x"));
	public final BoolSetting message = add(
		new BoolSetting("Nachricht", "Im Chat melden, wer sich wo ausgeloggt hat.", true));

	private static final class Seen {
		String name;
		AABB box;
		float health;
		int missing;
	}

	private record Spot(String name, AABB box, float health, String time, long created, ResourceKey<Level> dimension) {
	}

	private final Map<UUID, Seen> seen = new HashMap<>();
	private final Map<UUID, Spot> spots = new LinkedHashMap<>();
	private ClientPacketListener connection;
	private Level level;

	public LogoutSpots() {
		super("LogoutSpots", "Zeigt, wo sich Spieler in deiner Nähe ausgeloggt haben.", Category.RENDER);
	}

	@Override
	public String getSuffix() {
		return spots.isEmpty() ? null : Integer.toString(spots.size());
	}

	@Override
	protected void onDisable() {
		seen.clear();
		spots.clear();
	}

	@Override
	public void onTick() {
		ClientPacketListener current = mc.getConnection();
		if (!inGame() || current == null) {
			return;
		}
		if (connection != current) {
			connection = current;
			spots.clear();
			seen.clear();
		}
		if (level != mc.level) {
			// Andere Dimension: alle Spieler verschwinden auf einmal, das sind keine Logouts
			level = mc.level;
			seen.clear();
		}
		for (Seen s : seen.values()) {
			s.missing++;
		}
		for (AbstractClientPlayer player : mc.level.players()) {
			if (player == mc.player || current.getPlayerInfo(player.getUUID()) == null || AntiBot.isBot(player)) {
				continue;
			}
			Seen s = seen.computeIfAbsent(player.getUUID(), id -> new Seen());
			s.name = player.getGameProfile().name();
			s.box = player.getBoundingBox();
			s.health = player.getHealth();
			s.missing = 0;
		}
		Iterator<Map.Entry<UUID, Seen>> it = seen.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Seen> entry = it.next();
			Seen s = entry.getValue();
			if (s.missing == 0) {
				continue;
			}
			if (current.getPlayerInfo(entry.getKey()) == null && mc.level.getPlayerByUUID(entry.getKey()) == null) {
				addSpot(entry.getKey(), s);
				it.remove();
			} else if (s.missing > GRACE_TICKS) {
				it.remove(); // nur weggelaufen
			}
		}
		long now = System.currentTimeMillis();
		long keep = minutes.getInt() * 60_000L;
		spots.entrySet().removeIf(e -> current.getPlayerInfo(e.getKey()) != null
			|| keep > 0 && now - e.getValue().created() > keep);
	}

	private void addSpot(UUID id, Seen s) {
		spots.put(id, new Spot(s.name, s.box, s.health, LocalTime.now().format(TIME), System.currentTimeMillis(),
			mc.level.dimension()));
		if (message.isOn()) {
			Vec3 c = s.box.getCenter();
			Chat.info("\u00a7e" + s.name + "\u00a7r hat sich bei \u00a7e" + Math.round(c.x) + " " + Math.round(s.box.minY) + " "
				+ Math.round(c.z) + "\u00a7r ausgeloggt.");
		}
	}

	@Override
	public void onRender3D(Render3D r) {
		for (Spot spot : spots.values()) {
			if (spot.dimension() == mc.level.dimension()) {
				r.fillBox(spot.box(), 0x30000000 | color.getRgb(), true);
				r.outlineBox(spot.box(), 0xE0000000 | color.getRgb(), 1.5f, true);
			}
		}
	}

	@Override
	public void onRender2D(GuiGraphicsExtractor g, float partialTicks) {
		if (spots.isEmpty() || !inGame()) {
			return;
		}
		Projection.Projector projector = Projection.create(g.guiWidth(), g.guiHeight());
		for (Spot spot : spots.values()) {
			if (spot.dimension() != mc.level.dimension()) {
				continue;
			}
			Vec3 c = spot.box().getCenter();
			double[] s = projector.project(c.x, spot.box().maxY + 0.35, c.z);
			if (s != null) {
				Draw.label(g, mc.font, (float) s[0], (float) s[1], scale.getFloat(), color.getRgb(), spot.name(),
					Math.round(spot.health()) + " HP, " + spot.time() + " Uhr");
				g.guiRenderState.up();
			}
		}
	}
}
