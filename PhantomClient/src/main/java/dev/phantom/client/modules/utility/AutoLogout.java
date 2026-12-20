package dev.phantom.client.modules.utility;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.modules.combat.AntiBot;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Trennt die Verbindung, bevor es gefährlich wird: bei wenig Leben oder optional, sobald ein anderer Spieler
 * in die Nähe kommt. Getrennt wird genau so, als hätte dich der Server gekickt, mit dem Grund auf dem Bildschirm.
 */
public class AutoLogout extends Module {
	public final NumberSetting health = add(new NumberSetting("Leben unter",
		"Bei weniger Leben wird getrennt (20 = 10 Herzen).", 6, 1, 19, 1));
	public final BoolSetting playerNearby = add(new BoolSetting("Spieler in der Nähe",
		"Auch trennen, sobald ein anderer Spieler näher kommt.", false));
	public final NumberSetting range = add(new NumberSetting("Reichweite", "Abstand für \"Spieler in der Nähe\".",
		16, 4, 64, 2)).visibleWhen(playerNearby::isOn);
	public final BoolSetting disableAfter = add(new BoolSetting("Danach ausschalten",
		"Nach dem Trennen ausschalten, damit du beim nächsten Beitreten nicht sofort wieder rausfliegst.", true));

	private static boolean triggered;

	/** Für AutoReconnect: Hat AutoLogout die letzte Verbindung getrennt? Dann nicht gleich wieder verbinden. */
	public static boolean wasTriggered() {
		return triggered;
	}

	/** Wieder auf einem Server: von vorn. */
	public static void clearTriggered() {
		triggered = false;
	}

	public AutoLogout() {
		super("AutoLogout", "Trennt die Verbindung bei wenig Leben oder wenn Spieler kommen.", Category.UTILITY);
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.getConnection() == null || mc.player.isDeadOrDying()) {
			return;
		}
		String reason = null;
		if (mc.player.getHealth() < health.get()) {
			reason = "Leben unter " + health.getInt();
		} else if (playerNearby.isOn()) {
			for (Player other : mc.level.players()) {
				if (other != mc.player && !other.isSpectator() && !AntiBot.isBot(other)
					&& mc.player.distanceTo(other) < range.get()) {
					reason = other.getName().getString() + " ist in der Nähe";
					break;
				}
			}
		}
		if (reason == null) {
			return;
		}
		if (disableAfter.isOn()) {
			setEnabled(false);
		}
		triggered = true;
		mc.getConnection().getConnection().disconnect(Component.literal("[Phantom Client] AutoLogout: " + reason));
	}
}
