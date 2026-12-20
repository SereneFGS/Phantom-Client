package dev.phantom.client.modules.player;

import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import dev.phantom.client.module.Category;
import dev.phantom.client.module.Module;
import dev.phantom.client.util.Keys;

/** Baut automatisch den Block ab, auf den du schaust (wie gedrückte linke Maustaste). */
public class AutoMine extends Module {
	private boolean holding;

	public AutoMine() {
		super("AutoMine", "Baut den Block ab, auf den du schaust, ohne die Maus gedrückt zu halten.", Category.PLAYER);
	}

	@Override
	protected void onDisable() {
		release();
	}

	private void release() {
		if (holding) {
			holding = false;
			Keys.reset(mc.options.keyAttack);
		}
	}

	@Override
	public void onTick() {
		if (!inGame() || mc.screen != null) {
			release();
			return;
		}
		if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
			&& !mc.level.getBlockState(hit.getBlockPos()).isAir()) {
			Keys.hold(mc.options.keyAttack, true);
			holding = true;
		} else {
			release();
		}
	}
}
