package dev.phantom.client.modules.client;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;

public class NotificationsModule extends Module {
	public NotificationsModule() {
		super("Notifications", "Zeigt unten rechts eine Meldung, wenn ein Modul an- oder ausgeht.", Category.CLIENT);
		setEnabledSilently(true);
	}
}
