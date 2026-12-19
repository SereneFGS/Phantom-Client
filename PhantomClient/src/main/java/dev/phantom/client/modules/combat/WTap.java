package dev.phantom.client.modules.combat;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.BoolSetting;

/**
 * Setzt nach einem Sprint-Schlag den Sprint zurück, damit auch der nächste Schlag extra Rückstoß gibt.
 *
 * Minecraft gibt den Sprint-Rückstoß nur beim ersten Schlag eines Sprints, danach ist der Sprint für den Server
 * beendet. Beim echten W-Tap lässt man dafür kurz W los. Dieses Modul schickt stattdessen direkt nach dem Schlag
 * "Sprint aus" und "Sprint an" an den Server (Mixin {@code MultiPlayerGameModeMixin}).
 */
public class WTap extends Module {
	public final BoolSetting onlyPlayers = add(new BoolSetting("Nur Spieler",
		"Nur bei Schlägen auf Spieler zurücksetzen.", true));

	private boolean sprintedBeforeHit;

	public WTap() {
		super("WTap", "Setzt den Sprint nach jedem Schlag zurück für mehr Rückstoß.", Category.COMBAT);
	}

	/** Vom Mixin direkt vor dem Schlag: Sind wir gerade gesprintet? */
	public void beforeAttack(Entity target) {
		sprintedBeforeHit = isEnabled() && inGame() && mc.player.isSprinting()
			&& (!onlyPlayers.isOn() || target instanceof Player);
	}

	/** Vom Mixin direkt nach dem Schlag. */
	public void afterAttack() {
		if (!sprintedBeforeHit) {
			return;
		}
		sprintedBeforeHit = false;
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		player.connection.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.STOP_SPRINTING));
		player.connection.send(new ServerboundPlayerCommandPacket(player, ServerboundPlayerCommandPacket.Action.START_SPRINTING));
		player.setSprinting(true);
	}
}
