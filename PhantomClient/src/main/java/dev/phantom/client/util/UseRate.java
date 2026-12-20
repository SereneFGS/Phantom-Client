package dev.phantom.client.util;

import net.minecraft.client.Minecraft;

import dev.phantom.client.mixin.MinecraftAccessor;

/** Ersetzt die Wartezeit von Minecraft bei gehaltenem Rechtsklick (normal 4 Ticks) durch eine eigene. */
public final class UseRate {
	private int wait;

	/** @param pause Ticks Pause zwischen zwei Rechtsklicks. Jeden Tick aus onTick aufrufen */
	public void tick(int pause) {
		Minecraft mc = Minecraft.getInstance();
		if (!mc.options.keyUse.isDown()) {
			wait = 0;
		}
		// Minecraft zählt vor dem nächsten Klick noch um eins herunter, 2 heißt also: in diesem Tick nicht
		((MinecraftAccessor) mc).phantom$setRightClickDelay(wait > 0 ? 2 : 0);
		if (wait > 0) {
			wait--;
		} else if (mc.options.keyUse.isDown()) {
			wait = pause;
		}
	}
}
