package dev.tryhide.client.modules.utility;

import dev.tryhide.client.module.Category;
import dev.tryhide.client.module.Module;
import dev.tryhide.client.setting.BoolSetting;
import dev.tryhide.client.util.Chat;
import dev.tryhide.client.waypoints.WaypointManager;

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
				Chat.info("Gestorben bei \u00a7eX " + x + " Y " + y + " Z " + z + "\u00a7r. Wegpunkt \u00a7e" + name
					+ "\u00a7r gesetzt.");
			}
		}
		wasDead = dead;
	}
}
