package dev.vanta.client.modules.utility;

import dev.vanta.client.module.Category;
import dev.vanta.client.module.Module;
import dev.vanta.client.setting.BoolSetting;
import dev.vanta.client.util.Chat;
import dev.vanta.client.waypoints.WaypointManager;

/** Setzt beim Sterben einen Wegpunkt "Tod" und schreibt die Koordinaten in den Chat. */
public class DeathPoint extends Module {
	public final BoolSetting chat = add(new BoolSetting("Im Chat zeigen", "Koordinaten im Chat anzeigen.", true));
	public final BoolSetting keepOld = add(new BoolSetting("Alte behalten",
		"Jeder Tod bekommt einen eigenen Wegpunkt (Tod 1, Tod 2 ...). Aus = nur der letzte.", false));

	private boolean wasDead;
	private int counter;

	public DeathPoint() {
		super("Todespunkt", "Setzt beim Sterben automatisch einen Wegpunkt. Zeigen: Waypoints-Modul.", Category.UTILITY);
	}

	@Override
	public void onTick() {
		if (!inGame()) {
			wasDead = false;
			return;
		}
		boolean dead = mc.player.isDeadOrDying();
		if (dead && !wasDead) {
			int x = (int) Math.floor(mc.player.getX());
			int y = (int) Math.floor(mc.player.getY());
			int z = (int) Math.floor(mc.player.getZ());
			String name = keepOld.isOn() ? "Tod " + (++counter) : "Tod";
			WaypointManager.addAt(name, x, y, z);
			if (chat.isOn()) {
				Chat.info("Gestorben bei §eX %s Y %s Z %s§r. Wegpunkt §e%s§r gesetzt.", x, y, z, name);
			}
		}
		wasDead = dead;
	}
}
