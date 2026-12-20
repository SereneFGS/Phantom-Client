package dev.phantom.client.modules.player;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.render.Render3D;
import dev.phantom.client.setting.BoolSetting;
import dev.phantom.client.setting.ColorSetting;
import dev.phantom.client.setting.NumberSetting;

/**
 * Setzt Blöcke frei in die Luft.
 *
 * Normalerweise klickt man einen vorhandenen Block an, und der neue entsteht daneben. Klickt man dagegen eine Stelle an,
 * die selbst ersetzbar ist (zum Beispiel hohes Gras), kommt der Block genau dorthin. Luft zählt auch als ersetzbar, nur
 * kann man sie nicht anvisieren. AirPlace schickt deshalb so einen Klick direkt auf die leere Stelle.
 */
public class AirPlace extends Module {
	public final NumberSetting range = add(
		new NumberSetting("Reichweite", "So weit vor dir landet der Block.", 4, 1.5, 4.5, 0.1).suffix(" Bl."));
	public final NumberSetting delay = add(
		new NumberSetting("Verzögerung", "Ticks zwischen zwei Blöcken, wenn du die Taste hältst.", 4, 1, 20, 1));
	public final BoolSetting preview = add(
		new BoolSetting("Vorschau", "Umriss dort, wo der Block landen würde.", true));
	public final ColorSetting color = add(new ColorSetting("Farbe", "Farbe der Vorschau.", 0xFFFFFFFF))
		.visibleWhen(preview::isOn);

	private int wait;
	private boolean wasDown;

	public AirPlace() {
		super("AirPlace", "Rechtsklick in die Luft setzt dort einen Block.", Category.PLAYER);
	}

	/** Leere Stelle vor dir oder null, wenn du einen Block oder ein Wesen anschaust oder keinen Block hältst. */
	private BlockPos target(float partialTicks) {
		if (!inGame() || mc.gameMode == null || mc.player.isSpectator()
			|| mc.hitResult != null && mc.hitResult.getType() != HitResult.Type.MISS) {
			return null;
		}
		InteractionHand hand = hand();
		if (hand == null) {
			return null;
		}
		Vec3 eye = mc.player.getEyePosition(partialTicks);
		BlockPos pos = BlockPos.containing(eye.add(mc.player.getViewVector(partialTicks).scale(range.get())));
		if (!mc.level.isInWorldBounds(pos) || !mc.level.getBlockState(pos).canBeReplaced()) {
			return null;
		}
		BlockItem item = (BlockItem) mc.player.getItemInHand(hand).getItem();
		boolean free = mc.level.isUnobstructed(item.getBlock().defaultBlockState(), pos, CollisionContext.of(mc.player));
		return free ? pos : null;
	}

	private InteractionHand hand() {
		for (InteractionHand hand : InteractionHand.values()) {
			if (mc.player.getItemInHand(hand).getItem() instanceof BlockItem) {
				return hand;
			}
		}
		return null;
	}

	@Override
	public void onInteract() {
		boolean down = mc.options.keyUse.isDown();
		boolean first = down && !wasDown;
		wasDown = down;
		if (wait > 0) {
			wait--;
		}
		if (!down || wait > 0 && !first) {
			return;
		}
		BlockPos pos = target(1f);
		if (pos == null) {
			return;
		}
		InteractionHand hand = hand();
		Direction face = mc.player.getDirection().getOpposite();
		if (mc.gameMode.useItemOn(mc.player, hand, new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false))
			.consumesAction()) {
			mc.player.swing(hand);
			wait = delay.getInt();
		}
	}

	@Override
	public void onRender3D(Render3D r) {
		BlockPos pos = preview.isOn() && mc.screen == null ? target(r.partialTicks()) : null;
		if (pos != null) {
			AABB box = new AABB(pos).deflate(0.002);
			r.fillBox(box, 0x28000000 | color.getRgb(), false);
			r.outlineBox(box, 0xE0000000 | color.getRgb(), 1.5f, false);
		}
	}
}
