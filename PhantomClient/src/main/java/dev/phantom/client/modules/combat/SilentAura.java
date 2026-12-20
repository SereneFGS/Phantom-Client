package dev.phantom.client.modules.combat;

import dev.phantom.client.util.Rotations;

/**
 * Wie KillAura, nur bleibt deine Kamera, wo sie ist.
 *
 * Der Server bekommt die Drehung zum Ziel mit den normalen Bewegungs-Paketen. Damit du trotzdem dorthin läufst, wo du
 * hinschaust, rechnet {@link Rotations} die gedrückten Tasten passend um.
 *
 * Alles andere (Ziele suchen, Cooldown, Einstellungen) erbt SilentAura von KillAura.
 */
public class SilentAura extends KillAura {
	public SilentAura() {
		super("SilentAura", "Wie KillAura, aber deine Kamera dreht sich nicht mit.");
	}

	@Override
	protected Rotations.Mode rotationMode() {
		return Rotations.Mode.SILENT;
	}

	@Override
	protected boolean rotates() {
		return true;
	}
}
