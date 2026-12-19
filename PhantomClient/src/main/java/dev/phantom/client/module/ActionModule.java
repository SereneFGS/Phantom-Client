package dev.phantom.client.module;

/**
 * Modul, das beim Einschalten genau eine Aktion ausführt und sich danach selbst wieder ausschaltet
 * (z. B. ThrowPot oder AutoPearl). Am besten legst du dafür eine Taste fest: Taste drücken = Aktion.
 */
public abstract class ActionModule extends Module {
	protected ActionModule(String name, String description, Category category) {
		super(name, description, category);
	}

	/** Die eigentliche Aktion. Läuft im nächsten Tick nach dem Einschalten. */
	protected abstract void run();

	@Override
	public void onTick() {
		if (inGame() && mc.gameMode != null) {
			run();
		}
		setEnabled(false);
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
}
