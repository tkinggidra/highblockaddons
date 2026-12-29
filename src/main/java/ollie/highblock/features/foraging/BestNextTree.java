package ollie.highblock.features.foraging;

import java.util.List;
import java.util.function.ToDoubleFunction;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Picks the tree that gives the most per second, with the way there, the wait until it is back and the chopping. */
class BestNextTree {
	/** Measured from my own first 200 trees: getting going takes about this long, and then I fly past 25 blocks a second. */
	private static final double START_MS = 700;
	private static final double MS_PER_BLOCK = 40;
	/** Another tree has to be this much better before the mark jumps to it. */
	private static final double CLEARLY_BETTER = 1.15;

	private final ToDoubleFunction<Tree> worth;
	private final ToDoubleFunction<Tree> chopMs;
	private BlockPos current;

	/**
	 * @param worth  what a tree usually gives, in anything as long as it is the same for all
	 * @param chopMs how long I usually need for it
	 */
	BestNextTree(ToDoubleFunction<Tree> worth, ToDoubleFunction<Tree> chopMs) {
		this.worth = worth;
		this.chopMs = chopMs;
	}

	/**
	 * @param tags all trees of the wood I'm chopping that are ready or growing back
	 * @return null if there is none, or none of which we know when it is ready
	 */
	RegrowTimers.Tag choose(List<RegrowTimers.Tag> tags, Vec3 me) {
		RegrowTimers.Tag best = null;
		RegrowTimers.Tag same = null;
		for (RegrowTimers.Tag tag : tags) {
			if (tag.kind() == RegrowTimers.Kind.GONE) continue;
			if (tag.key().equals(current)) same = tag;
			if (best == null || perSecond(tag, me) > perSecond(best, me)) best = tag;
		}
		if (same != null && perSecond(best, me) < perSecond(same, me) * CLEARLY_BETTER) best = same;
		current = best == null ? null : best.key();
		return best;
	}

	private double perSecond(RegrowTimers.Tag tag, Vec3 me) {
		double way = START_MS + tag.tree().trunk().distanceTo(me) * MS_PER_BLOCK;
		return worth.applyAsDouble(tag.tree()) / (Math.max(way, tag.ms()) + chopMs.applyAsDouble(tag.tree())) * 1000;
	}
}
