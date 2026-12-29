package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import ollie.highblock.core.Moment;

import net.minecraft.core.BlockPos;

/**
 * Says when I can leave a tree: my running hits will take it past the point where it falls. If it doesn't fall in time
 * after all, it says that too. Each tree is on its own, as I am often at the next one while the last still burns.
 */
class DoneSignal implements TreeWatcher.Listener {
	enum Stage { CHOPPING, DONE, NOT_DONE }

	interface Listener {
		/** @param first whether it is the first time for this tree, since it was whole */
		void onStage(TreeWatcher.Watched tree, Stage stage, boolean first, Moment now);
	}

	private static class State {
		private Stage stage = Stage.CHOPPING;
		private Moment doneAt;
		private Moment lastGone;
		/** When it should fall, in milliseconds after doneAt. */
		private long fallsAfterMs;
		private boolean hitAgain;
		private boolean wasDone;
		private boolean wasNotDone;
	}

	/** A tree has stood for a second before its last log went. */
	private static final long LATE_MS = 1_500;
	/** My hits together seldom take this many in one tick. */
	private static final int FALL_LOGS = 8;
	private static final double MOST_LEFT = 0.1;

	private final RunningHits hits;
	private final Map<TreeType, DoneMargin> margins;
	private final Listener listener;
	private final Map<BlockPos, State> states = new HashMap<>();

	/** @param margins the woods it works for, each with what it learned */
	DoneSignal(RunningHits hits, Map<TreeType, DoneMargin> margins, Listener listener) {
		this.hits = hits;
		this.margins = margins;
		this.listener = listener;
	}

	/** For another world. */
	void clear() {
		states.clear();
	}

	void onClick(TreeWatcher.Watched tree) {
		State state = states.get(tree.key());
		if (state != null) state.hitAgain = true;
	}

	@Override
	public void onSeen(TreeWatcher.Watched tree, Moment now) {
		states.remove(tree.key()); // We lost sight of it, so we don't know what happened.
	}

	@Override
	public void onChanged(TreeWatcher.Watched tree, int before, List<BlockPos> gone, List<BlockPos> back, Moment now) {
		State state = states.get(tree.key());
		if (state == null) return;
		if (!gone.isEmpty()) state.lastGone = now;
		boolean fell = tree.left() == 0 || leftSomeLogs(tree, gone);
		if (fell && state.stage == Stage.DONE) {
			margins.get(tree.tree().type()).add(state.hitAgain ? DoneMargin.Ending.HELPED : DoneMargin.Ending.RIGHT, tree, now.msSince(state.doneAt), now.epochMs());
		}
		if (fell || !back.isEmpty()) states.remove(tree.key());
	}

	/** Many logs at once near the end means that it fell. Now and then a few logs stay until it is back. */
	private static boolean leftSomeLogs(TreeWatcher.Watched tree, List<BlockPos> gone) {
		return gone.size() >= FALL_LOGS && tree.left() <= MOST_LEFT * tree.size();
	}

	/**
	 * Call every tick, after the trees were looked at.
	 *
	 * @param fallsAt the part of a tree that has to be gone, such as 0.85
	 * @param isOn    the woods I want it for
	 */
	void tick(TreeWatcher watcher, double fallsAt, Predicate<TreeType> isOn, Moment now) {
		for (TreeWatcher.Watched tree : watcher.all()) {
			DoneMargin margin = margins.get(tree.tree().type());
			if (margin == null || !isOn.test(tree.tree().type()) || tree.left() == 0 || !hits.isMine(tree)) continue;
			State state = states.computeIfAbsent(tree.key(), key -> new State());
			if (state.stage == Stage.DONE) {
				if (isLate(state, now)) notDone(tree, state, now);
				continue;
			}
			double needed = tree.left() - tree.size() * (1 - fallsAt);
			if (needed <= 0) continue; // It should fall any moment, or the setting is too low.
			RunningHits.Outlook outlook = hits.outlook(tree, now);
			if (margin.isEnough(outlook.logs().size(), needed)) done(tree, state, outlook.ms().get((int) Math.ceil(needed) - 1), now);
		}
	}

	private static boolean isLate(State state, Moment now) {
		return now.msSince(state.doneAt) > state.fallsAfterMs + LATE_MS && now.msSince(state.lastGone) > LATE_MS;
	}

	private void done(TreeWatcher.Watched tree, State state, long fallsAfterMs, Moment now) {
		state.stage = Stage.DONE;
		state.doneAt = now;
		state.lastGone = now;
		state.fallsAfterMs = fallsAfterMs;
		state.hitAgain = false;
		listener.onStage(tree, Stage.DONE, !state.wasDone, now);
		state.wasDone = true;
	}

	private void notDone(TreeWatcher.Watched tree, State state, Moment now) {
		margins.get(tree.tree().type()).add(DoneMargin.Ending.WRONG, tree, now.msSince(state.doneAt), now.epochMs());
		state.stage = Stage.NOT_DONE;
		listener.onStage(tree, Stage.NOT_DONE, !state.wasNotDone, now);
		state.wasNotDone = true;
	}

	/** The trees we can see that are at this stage. */
	List<Tree> at(Stage stage, TreeWatcher watcher) {
		List<Tree> found = new ArrayList<>();
		if (states.isEmpty()) return found;
		for (TreeWatcher.Watched tree : watcher.all()) {
			State state = states.get(tree.key());
			if (state != null && state.stage == stage) found.add(tree.tree());
		}
		return found;
	}
}
