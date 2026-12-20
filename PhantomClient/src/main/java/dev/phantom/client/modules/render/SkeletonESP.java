package dev.phantom.client.modules.render;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ColorSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Zeichnet Spieler als Strichmännchen, auch durch Wände.
 *
 * Die Knochen werden aus Position, Körperdrehung und Laufanimation nachgebaut: Hüfte, Wirbelsäule, Schultern, Kopf,
 * Arme und Beine. Arme und Beine schwingen wie bei Minecraft mit cos(Laufposition * 0,6662), die Beine gegenläufig.
 * Eine kurze Linie vom Kopf zeigt, wohin der Spieler schaut.
 */
public class SkeletonESP extends Module {
	public final ColorSetting color = add(new ColorSetting("Farbe", "Farbe der Anzeige.", 0xFFFFFFFF));
	public final NumberSetting width = add(new NumberSetting("Linienbreite", "Dicke der Linien.", 1.5, 1.0, 5.0, 0.5));
	public final NumberSetting range = add(new NumberSetting("Reichweite", "Maximale Entfernung in Blöcken.", 64, 8, 256, 8));
	public final BoolSetting throughWalls = add(new BoolSetting("Durch Wände", "Auch hinter Blöcken zeichnen.", true));

	public SkeletonESP() {
		super("SkeletonESP", "Zeichnet Spieler als Strichmännchen, auch durch Wände.", Category.RENDER);
	}

	@Override
	public void onRender3D(Render3D render) {
		if (!inGame()) {
			return;
		}
		float pt = render.partialTicks();
		for (Player player : mc.level.players()) {
			if (player == mc.player || player.isSpectator() || mc.player.distanceTo(player) > range.get()) {
				continue;
			}
			drawSkeleton(render, player, pt);
		}
	}

	private void drawSkeleton(Render3D render, Player player, float pt) {
		int argb = color.getArgb();
		float w = width.getFloat();
		boolean walls = throughWalls.isOn();

		Vec3 base = player.getPosition(pt);
		double yaw = Math.toRadians(Mth.rotLerp(pt, player.yBodyRotO, player.yBodyRot));
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));

		boolean crouching = player.isCrouching();
		double hipY = crouching ? 0.6 : 0.75;
		double shoulderY = crouching ? 1.15 : 1.4;
		double headY = crouching ? 1.5 : 1.8;

		float limb = player.walkAnimation.position(pt);
		float speed = Math.min(1f, player.walkAnimation.speed(pt));
		double legSwing = Math.cos(limb * 0.6662) * 1.4 * speed;
		double armSwing = Math.cos(limb * 0.6662) * speed;

		Vec3 hip = base.add(0, hipY, 0);
		Vec3 hipLeft = hip.add(right.scale(-0.12));
		Vec3 hipRight = hip.add(right.scale(0.12));
		Vec3 neck = base.add(0, shoulderY, 0);
		Vec3 shoulderLeft = neck.add(right.scale(-0.35));
		Vec3 shoulderRight = neck.add(right.scale(0.35));
		Vec3 headTop = base.add(0, headY, 0);

		render.line(hipLeft, hipRight, argb, w, walls);
		render.line(shoulderLeft, shoulderRight, argb, w, walls);
		render.line(hip, neck, argb, w, walls);
		render.line(neck, headTop, argb, w, walls);
		render.line(hipRight, limbEnd(hipRight, forward, legSwing, hipY), argb, w, walls);
		render.line(hipLeft, limbEnd(hipLeft, forward, -legSwing, hipY), argb, w, walls);
		render.line(shoulderRight, limbEnd(shoulderRight, forward, -armSwing, 0.7), argb, w, walls);
		render.line(shoulderLeft, limbEnd(shoulderLeft, forward, armSwing, 0.7), argb, w, walls);

		Vec3 headCenter = base.add(0, (shoulderY + headY) / 2, 0);
		render.line(headCenter, headCenter.add(player.getViewVector(pt).scale(0.35)), argb, w, walls);
	}

	/** Ende eines Arms/Beins: vom Gelenk nach unten, um den Schwung-Winkel nach vorne oder hinten gekippt. */
	private static Vec3 limbEnd(Vec3 joint, Vec3 forward, double angle, double length) {
		return joint.add(forward.scale(Math.sin(angle) * length)).add(0, -Math.cos(angle) * length, 0);
	}
}
