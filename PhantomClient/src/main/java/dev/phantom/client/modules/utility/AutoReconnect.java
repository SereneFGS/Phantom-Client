package dev.phantom.client.modules.utility;

import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.setting.NumberSetting;

/**
 * Verbindet nach einem Kick oder Verbindungsabbruch automatisch neu mit dem letzten Server.
 */
public class AutoReconnect extends Module {
	public final NumberSetting delay = add(
		new NumberSetting("Wartezeit", "Sekunden bis zum Neuverbinden.", 5, 1, 60, 1).suffix("s"));

	private ServerData lastServer;
	private int countdown = -1;

	public AutoReconnect() {
		super("AutoReconnect", "Verbindet nach einem Kick automatisch neu.", Category.UTILITY);
	}

	@Override
	public String getSuffix() {
		return countdown > 0 ? (countdown / 20 + 1) + "s" : null;
	}

	@Override
	public void onTick() {
		ServerData current = mc.getCurrentServer();
		if (current != null && mc.player != null) {
			lastServer = current;
			AutoLogout.clearTriggered();
			countdown = -1;
			return;
		}
		if (!(mc.screen instanceof DisconnectedScreen) || lastServer == null || AutoLogout.wasTriggered()) {
			countdown = -1;
			return;
		}
		if (countdown < 0) {
			countdown = delay.getInt() * 20;
			return;
		}
		if (--countdown > 0) {
			return;
		}
		countdown = -1;
		ServerData target = lastServer;
		ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), mc,
			ServerAddress.parseString(target.ip), target, false, null);
	}
}
