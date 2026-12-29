package ollie.highblock.features.foraging;

import java.util.Comparator;
import java.util.List;

import ollie.highblock.core.Moment;

/**
 * Works out which of the trees I hit a gift is for. The gift itself only says "Fig Tree", not which one. With several
 * trees falling at once, my last hit says little; the tree that vanished when the gift came is the one.
 */
public final class GiftMatcher {
	/** Two trees that vanish this close together can't be told apart. We only look once per tick, which is 50 ms. */
	private static final long SAME_TIME_MS = 150;
	/** A tree that vanished longer than this before or after the gift probably isn't what the gift is for. */
	private static final long NEAR_GIFT_MS = 1000;
	/** How far the gift's percentage may be from what we counted, in percentage points. */
	private static final double CUT_MARGIN = 10;

	/**
	 * @param tree    the best guess, or null if there is none
	 * @param problem why the guess may be wrong, or null if it is certain
	 */
	public record Match(HitTree tree, String problem) {
	}

	private GiftMatcher() {
	}

	/** @param cutPercent from the gift, or null */
	public static Match match(TreeType type, Moment giftAt, Double cutPercent, List<HitTree> hitTrees) {
		if (type == null) return new Match(null, "the gift names no tree type we know");

		// A tree I started on after the gift arrived can't be the one it is for.
		List<HitTree> candidates = hitTrees.stream()
				.filter(tree -> tree.type() == type && tree.firstHit().msSince(giftAt) <= 0)
				.toList();
		if (candidates.isEmpty()) return new Match(null, "I hit no " + type.key() + " tree before this gift");

		// 1. The normal case: one tree vanished when the gift came.
		List<HitTree> vanished = candidates.stream()
				.filter(tree -> tree.goneAt() != null && msFromGift(tree, giftAt) <= NEAR_GIFT_MS)
				.sorted(Comparator.comparingLong(tree -> msFromGift(tree, giftAt)))
				.toList();
		List<HitTree> fitting = candidates.stream().filter(tree -> fits(tree, cutPercent)).toList();
		if (!vanished.isEmpty()) {
			HitTree best = vanished.getFirst();
			List<HitTree> sameTime = vanished.stream()
					.filter(tree -> Math.abs(tree.goneAt().msSince(best.goneAt())) <= SAME_TIME_MS)
					.toList();
			List<HitTree> sameTimeAndFitting = sameTime.stream().filter(fitting::contains).toList();
			if (sameTime.size() > 1 && sameTimeAndFitting.size() != 1) {
				return new Match(best, "two trees vanished at about the same moment");
			}
			HitTree tree = sameTimeAndFitting.size() == 1 ? sameTimeAndFitting.getFirst() : best;
			// A percentage that fits no tree is normal: others helped. But if it fits another tree, go on to step 2.
			if (fitting.contains(tree) || fitting.isEmpty()) return certainUnlessMaybeFinished(tree);
		}

		// 2. The gift of a tree I left unfinished. It may still stand, but then it is cut about as far as the gift says.
		if (fitting.size() == 1) {
			HitTree tree = fitting.getFirst();
			if (tree.goneAt() == null || msFromGift(tree, giftAt) <= NEAR_GIFT_MS) return certainUnlessMaybeFinished(tree);
			return new Match(tree, "the tree vanished " + tree.goneAt().msSince(giftAt) + " ms from the gift");
		}
		if (!fitting.isEmpty()) return new Match(latestHit(fitting), fitting.size() + " trees fit the cut percent, picked the one I hit last");

		// 3. Nothing to go on.
		return new Match(latestHit(candidates), "no tree vanished or fits the cut percent, picked the one I hit last");
	}

	private static Match certainUnlessMaybeFinished(HitTree tree) {
		return new Match(tree, tree.maybeFinished() ? "an earlier unsure gift may have been for this tree" : null);
	}

	private static boolean fits(HitTree tree, Double cutPercent) {
		return cutPercent != null && Math.abs(tree.percentCut() - cutPercent) <= CUT_MARGIN;
	}

	private static HitTree latestHit(List<HitTree> trees) {
		return trees.stream().max(Comparator.comparingLong(tree -> tree.lastHit().nanos())).orElseThrow();
	}

	private static long msFromGift(HitTree tree, Moment giftAt) {
		return Math.abs(tree.goneAt().msSince(giftAt));
	}
}
