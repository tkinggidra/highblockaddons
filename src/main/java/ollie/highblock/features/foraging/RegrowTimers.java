package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ollie.highblock.core.Moment;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Knows which trees are growing back and which are ready, and picks the ones to show: the closest of the wood I
 * chopped last. A timer starts when we see a tree fall, whoever chopped it.
 */
class RegrowTimers implements TreeWatcher.Listener {
	enum Kind {
		/** It fell, but we don't know yet how long this wood takes. */
		GONE,
		GROWING, READY
	}

	/**
	 * @param ms    since it fell for GONE, until it is back for GROWING (0 or less if it is late), 0 for READY
	 * @param sure  whether the time is measured well enough
	 * @param alpha 1, and less while it fades
	 */
	record Tag(Tree tree, BlockPos key, Kind kind, long ms, boolean sure, float alpha) {
	}

	private static class State {
		/** Null if it isn't growing back, or if we didn't see it fall. */
		private Moment fellAt;
		private Moment lastChange;
		/** With how many logs it counted as ready, or 0 if it isn't. */
		private int readyWith;
		private Moment chopStarted;
		private Moment myHit;
	}

	private static final double WHOLE = 0.9;
	/** If it stops growing halfway, that is as whole as it gets. */
	private static final long STOPPED_MS = 3_000;
	private static final long MINE_MS = 15_000;
	private static final long FADE_MS = 500;
	/** While I stand this close to the tree I just felled, it takes no place from the others. */
	private static final double NEXT_TO = 16;

	private final RegrowTimes times;
	private final Map<BlockPos, State> states = new HashMap<>();
	private TreeType lastWood;
	private BlockPos lastFelled;

	RegrowTimers(RegrowTimes times) {
		this.times = times;
	}

	/** Another lobby has its own trees. The wood I chop stays the same. */
	void clear() {
		states.clear();
		lastFelled = null;
	}

	void onHit(BlockPos key, Moment now) {
		states.computeIfAbsent(key, k -> new State()).myHit = now;
	}

	/** A Tree Gift: I surely chopped this wood, also if I only threw my axe. */
	void onGift(TreeType type) {
		if (type != null) lastWood = type;
	}

	@Override
	public void onSeen(TreeWatcher.Watched tree, Moment now) {
		State state = states.computeIfAbsent(tree.key(), k -> new State());
		state.readyWith = isWhole(tree) ? tree.left() : 0;
		state.chopStarted = null;
		state.lastChange = now;
		// It may have grown back and fallen again while we couldn't see it, unless there wasn't enough time for that.
		RegrowTimes.Estimate estimate = times.estimate(tree.tree().type(), tree.size());
		boolean stillTheSame = tree.left() == 0 && state.fellAt != null && estimate != null && now.msSince(state.fellAt) < estimate.ms();
		if (!stillTheSame) state.fellAt = null;
	}

	@Override
	public void onChanged(TreeWatcher.Watched tree, int before, List<BlockPos> gone, List<BlockPos> back, Moment now) {
		State state = states.computeIfAbsent(tree.key(), k -> new State());
		state.lastChange = now;
		if (tree.left() == 0) {
			state.fellAt = now;
			state.readyWith = 0;
			state.chopStarted = null;
			if (state.myHit != null && now.msSince(state.myHit) <= MINE_MS) {
				lastWood = tree.tree().type();
				lastFelled = tree.key();
			}
		} else if (state.readyWith > 0 && tree.left() < state.readyWith) {
			state.readyWith = 0;
			state.chopStarted = now;
		} else if (state.readyWith == 0 && !back.isEmpty() && isWhole(tree)) {
			grewBack(tree, state, now, now);
		}
	}

	private static boolean isWhole(TreeWatcher.Watched tree) {
		return tree.left() >= tree.size() * WHOLE;
	}

	private void grewBack(TreeWatcher.Watched tree, State state, Moment at, Moment now) {
		if (state.fellAt != null) times.add(tree.tree().type(), tree.size(), at.msSince(state.fellAt), now.epochMs());
		state.fellAt = null;
		state.readyWith = tree.left();
		state.chopStarted = null;
		if (tree.key().equals(lastFelled)) lastFelled = null;
	}

	/** All trees of the wood I chop that are ready or growing back, but not one that is being chopped. */
	List<Tag> all(TreeWatcher watcher, Moment now) {
		if (lastWood == null) return List.of();
		List<Tag> tags = new ArrayList<>();
		for (TreeWatcher.Watched tree : watcher.all()) {
			State state = states.get(tree.key());
			if (tree.tree().type() == lastWood && state != null && (state.readyWith > 0 || state.fellAt != null)) tags.add(tag(tree, state, now));
		}
		return tags;
	}

	/** The tags to draw now. */
	List<Tag> tags(TreeWatcher watcher, Vec3 me, int most, Moment now) {
		if (lastWood == null) return List.of();
		List<Tag> tags = new ArrayList<>();
		List<TreeWatcher.Watched> places = new ArrayList<>();
		for (TreeWatcher.Watched tree : watcher.all()) {
			State state = states.get(tree.key());
			if (tree.tree().type() != lastWood || state == null) continue;
			if (state.fellAt != null && tree.left() >= tree.size() / 2 && now.msSince(state.lastChange) >= STOPPED_MS) {
				grewBack(tree, state, state.lastChange, now);
			}
			if (state.chopStarted != null) {
				float alpha = 1 - now.msSince(state.chopStarted) / (float) FADE_MS;
				if (alpha > 0) tags.add(new Tag(tree.tree(), tree.key(), Kind.READY, 0, true, alpha));
			} else if (state.readyWith > 0 || state.fellAt != null) {
				boolean justFelled = tree.key().equals(lastFelled) && distance(tree, me) <= NEXT_TO;
				if (justFelled) tags.add(tag(tree, state, now));
				else places.add(tree);
			}
		}
		places.sort(Comparator.comparingDouble(tree -> distance(tree, me)));
		places.stream().limit(most).forEach(tree -> tags.add(tag(tree, states.get(tree.key()), now)));
		return tags;
	}

	/** Null if it isn't growing back, or if we don't know how long that takes. */
	Tag growing(TreeWatcher.Watched tree, Moment now) {
		State state = states.get(tree.key());
		if (state == null || state.fellAt == null) return null;
		Tag tag = tag(tree, state, now);
		return tag.kind() == Kind.GROWING ? tag : null;
	}

	private Tag tag(TreeWatcher.Watched tree, State state, Moment now) {
		if (state.fellAt == null) return new Tag(tree.tree(), tree.key(), Kind.READY, 0, true, 1);
		long gone = now.msSince(state.fellAt);
		RegrowTimes.Estimate estimate = times.estimate(tree.tree().type(), tree.size());
		if (estimate == null) return new Tag(tree.tree(), tree.key(), Kind.GONE, gone, true, 1);
		return new Tag(tree.tree(), tree.key(), Kind.GROWING, estimate.ms() - gone, estimate.sure(), 1);
	}

	private static double distance(TreeWatcher.Watched tree, Vec3 me) {
		return tree.tree().trunk().distanceTo(me);
	}
}
