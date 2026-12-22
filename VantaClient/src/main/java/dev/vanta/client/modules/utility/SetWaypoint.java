package dev.vanta.client.modules.utility;

import dev.vanta.client.module.ActionModule;
import dev.vanta.client.module.Category;
import dev.vanta.client.util.Chat;
import dev.vanta.client.waypoints.WaypointManager;
import dev.vanta.client.waypoints.WaypointManager.Waypoint;

/** Setzt per Taste einen Wegpunkt an deiner Position ("Punkt 1", "Punkt 2" ...). Gezeigt wird er vom Modul Waypoints. */
public class SetWaypoint extends ActionModule {
	public SetWaypoint() {
		super("Wegpunkt setzen", "Taste belegen: setzt einen Wegpunkt an deiner Position. Zeigen: Waypoints-Modul.",
			Category.UTILITY);
	}

	@Override
	protected void run() {
		int n = 1;
		while (exists("Punkt " + n)) {
			n++;
		}
		Waypoint w = WaypointManager.add("Punkt " + n);
		if (w != null) {
			Chat.info("Wegpunkt §e%s§r gesetzt bei %s %s %s", w.name(), w.x(), w.y(), w.z());
		}
	}

	private static boolean exists(String name) {
		for (Waypoint w : WaypointManager.visible()) {
			if (w.name().equalsIgnoreCase(name)) {
				return true;
			}
		}
		return false;
	}
}
