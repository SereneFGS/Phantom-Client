package dev.phantom.client.util;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundEntityEventPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.player.Player;

import dev.phantom.client.module.Modules;

/** Zählt, wie viele Totems jeder Spieler verbraucht hat. */
public final class PopTracker {
	private PopTracker() {
	}

	private static final Map<UUID, Integer> POPS = new HashMap<>();
	private static final Map<UUID, String> NAMES = new HashMap<>();
	private static Object lastLevel;
	private static int ownPops;

	/** Aus dem Netzwerk-Thread: nur Totem-Ereignisse herauspicken und im Spiel-Thread verarbeiten. */
	public static void onPacket(Packet<?> packet) {
		if (!(packet instanceof ClientboundEntityEventPacket event)
			|| event.getEventId() != EntityEvent.PROTECTED_FROM_DEATH) {
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (mc.level == null) {
				return;
			}
			Entity entity = event.getEntity(mc.level);
			if (entity instanceof Player player) {
				onPop(player);
			}
		});
	}

	private static void onPop(Player player) {
		Minecraft mc = Minecraft.getInstance();
		UUID id = player.getUUID();
		int count = POPS.merge(id, 1, Integer::sum);
		NAMES.put(id, player.getName().getString());
		boolean self = player == mc.player;
		if (self) {
			ownPops++;
		}
		var module = Modules.POP_COUNTER;
		if (module == null || !module.isEnabled() || (self && !module.own.isOn())) {
			return;
		}
		if (self) {
			Chat.info("Du hast §c%s§r Totems verbraucht.", count);
		} else {
			Chat.info("§e%s§r hat §c%s§r Totems verbraucht.", player.getName().getString(), count);
		}
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != lastLevel) {
			lastLevel = mc.level;
			POPS.clear();
			NAMES.clear();
		}
		if (mc.level == null || POPS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, Integer>> it = POPS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Integer> e = it.next();
			Player player = mc.level.getPlayerByUUID(e.getKey());
			if (player == null || !player.isDeadOrDying()) {
				continue;
			}
			var module = Modules.POP_COUNTER;
			boolean self = player == mc.player;
			if (module != null && module.isEnabled() && module.deaths.isOn() && (!self || module.own.isOn())) {
				if (self) {
					Chat.info("Du bist nach §c%s§r Totems gestorben.", e.getValue());
				} else {
					Chat.info("§e%s§r ist nach §c%s§r Totems gestorben.", NAMES.getOrDefault(e.getKey(), "?"), e.getValue());
				}
			}
			it.remove();
		}
	}

	/** Pops des eigenen Spielers in dieser Sitzung. */
	public static int ownPops() {
		return ownPops;
	}

	public static void resetOwn() {
		ownPops = 0;
	}
}
