package dev.phantom.client.modules.render;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.ColorSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Zeigt die Flugbahn von Pfeilen, Enderperlen, Schneebällen, Tränken und Dreizacken, bevor du wirfst oder schießt.
 *
 * Die Flugbahn wird Schritt für Schritt (ein Schritt = ein Tick) nachgerechnet, mit denselben Werten wie Minecraft:
 * Position += Geschwindigkeit, Geschwindigkeit *= Luftwiderstand (0,99), Geschwindigkeit.y -= Schwerkraft.
 * Trifft die Bahn einen Block oder ein Wesen, endet sie dort, und an der Stelle erscheint eine kleine Box
 * (rot, wenn ein Wesen getroffen wird).
 */
public class Trajectories extends Module {
	public final ColorSetting color = add(new ColorSetting("Farbe", "Farbe der Anzeige.", 0xFF7C4DFF));
	public final NumberSetting width = add(new NumberSetting("Linienbreite", "Dicke der Linien.", 2.0, 1.0, 5.0, 0.5));

	/** Startgeschwindigkeit, Schwerkraft und Wurfwinkel-Versatz eines Geschosses. */
	private record Spec(double speed, double gravity, float pitchOffset) {
	}

	public Trajectories() {
		super("Trajectories", "Zeigt die Flugbahn von Pfeilen, Perlen und Tränken.", Category.RENDER);
	}

	@Override
	public void onRender3D(Render3D render) {
		if (!inGame()) {
			return;
		}
		LocalPlayer player = mc.player;
		Spec spec = spec(player, player.getMainHandItem());
		if (spec == null) {
			spec = spec(player, player.getOffhandItem());
		}
		if (spec == null) {
			return;
		}

		float pt = render.partialTicks();
		Vec3 pos = player.getEyePosition(pt).subtract(0, 0.1, 0);
		double yaw = Math.toRadians(player.getViewYRot(pt));
		double pitch = Math.toRadians(player.getViewXRot(pt) + spec.pitchOffset());
		Vec3 velocity = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch))
			.scale(spec.speed());
		Vec3 own = player.getDeltaMovement();
		velocity = velocity.add(own.x, player.onGround() ? 0 : own.y, own.z);

		List<AABB> targets = new ArrayList<>();
		for (Entity entity : mc.level.entitiesForRendering()) {
			if (entity instanceof LivingEntity living && living != player && living.isAlive()
				&& player.distanceTo(living) < 160) {
				targets.add(living.getBoundingBox().inflate(0.3));
			}
		}

		int argb = color.getArgb();
		float lineWidth = width.getFloat();
		boolean hitEntity = false;
		Vec3 prev = pos;
		simulation:
		for (int step = 0; step < 300; step++) {
			Vec3 next = prev.add(velocity);
			// In 4 kleinen Teilschritten prüfen, damit schnelle Pfeile nicht durch dünne Wände fliegen.
			for (int sub = 1; sub <= 4; sub++) {
				Vec3 point = prev.add(velocity.scale(sub / 4.0));
				for (AABB target : targets) {
					if (target.contains(point)) {
						hitEntity = true;
					}
				}
				BlockPos block = BlockPos.containing(point.x, point.y, point.z);
				if (hitEntity || !mc.level.getBlockState(block).getCollisionShape(mc.level, block).isEmpty()) {
					render.line(prev, point, argb, lineWidth, false);
					prev = point;
					break simulation;
				}
			}
			render.line(prev, next, argb, lineWidth, false);
			prev = next;
			velocity = velocity.scale(0.99).subtract(0, spec.gravity(), 0);
			if (prev.y < -128) {
				break;
			}
		}

		AABB end = new AABB(prev.x - 0.2, prev.y - 0.2, prev.z - 0.2, prev.x + 0.2, prev.y + 0.2, prev.z + 0.2);
		render.outlineBox(end, hitEntity ? 0xFFFF5252 : argb, lineWidth, true);
	}

	/** Werte für das Item in der Hand, oder null, wenn es nichts zum Werfen/Schießen ist. */
	private static Spec spec(LocalPlayer player, ItemStack stack) {
		if (stack.is(Items.BOW)) {
			if (!player.isUsingItem()) {
				return null;
			}
			float power = BowItem.getPowerForTime(player.getTicksUsingItem());
			return power < 0.1f ? null : new Spec(3.0 * power, 0.05, 0f);
		}
		if (stack.is(Items.CROSSBOW)) {
			return CrossbowItem.isCharged(stack) ? new Spec(3.15, 0.05, 0f) : null;
		}
		if (stack.is(Items.TRIDENT)) {
			return player.isUsingItem() ? new Spec(2.5, 0.05, 0f) : null;
		}
		if (stack.is(Items.ENDER_PEARL) || stack.is(Items.SNOWBALL) || stack.is(Items.EGG)) {
			return new Spec(1.5, 0.03, 0f);
		}
		if (stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) {
			return new Spec(0.5, 0.05, -20f);
		}
		if (stack.is(Items.EXPERIENCE_BOTTLE)) {
			return new Spec(0.7, 0.07, -20f);
		}
		return null;
	}
}
