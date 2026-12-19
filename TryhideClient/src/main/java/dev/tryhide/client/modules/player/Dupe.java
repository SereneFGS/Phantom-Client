package dev.tryhide.client.modules.player;

import java.util.UUID;

import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.NumberSetting;
import dev.tryhide.client.util.Chat;

/**
 * Kopiert das Item in deiner Hand. Funktioniert nur in deiner eigenen Einzelspieler-Welt, weil es direkt den
 * eingebauten Server benutzt. Auf fremden Servern passiert nichts.
 */
public class Dupe extends Module {
	public final NumberSetting copies = add(new NumberSetting("Kopien", "Wie viele Kopien pro Druck.", 1, 1, 9, 1));

	private boolean turnOff;

	public Dupe() {
		super("Dupe", "Kopiert das Item in deiner Hand. Nur im Einzelspieler.", Category.PLAYER);
	}

	@Override
	public boolean savesState() {
		return false;
	}

	@Override
	public boolean showsInArrayList() {
		return false;
	}

	@Override
	protected boolean showsNotifications() {
		return false;
	}

	@Override
	protected void onEnable() {
		turnOff = true;
		duplicate();
	}

	@Override
	public void onTick() {
		if (turnOff) {
			turnOff = false;
			setEnabled(false);
		}
	}

	private void duplicate() {
		IntegratedServer server = mc.getSingleplayerServer();
		if (server == null || mc.player == null) {
			Chat.info("Dupe geht nur im Einzelspieler.");
			return;
		}
		UUID id = mc.player.getUUID();
		int n = copies.getInt();
		server.execute(() -> {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player == null) {
				return;
			}
			ItemStack held = player.getMainHandItem();
			if (held.isEmpty()) {
				mc.execute(() -> Chat.info("Nimm zuerst ein Item in die Hand."));
				return;
			}
			String name = held.getHoverName().getString();
			int count = held.getCount();
			for (int i = 0; i < n; i++) {
				ItemStack copy = held.copy();
				if (!player.getInventory().add(copy)) {
					player.drop(copy, false);
				}
			}
			mc.execute(() -> Chat.info(n * count + "x \u00a7e" + name + "\u00a7r kopiert."));
		});
	}
}
