package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import ollie.highblock.core.Moment;

import net.minecraft.core.BlockPos;

/**
 * My hits that are still eating. A hit doesn't take its logs at once: the first goes about 0.2 seconds after my click,
 * and then one more every 0.1 seconds. So several hits run at the same time, and they take logs from each other.
 */
class RunningHits implements TreeWatcher.Listener {
	/**
	 * What the running hits should still take.
	 *
	 * @param logs in the order they go
	 * @param ms   for each log, in how many milliseconds
	 */
	record Outlook(List<BlockPos> logs, List<Long> ms) {
		static final Outlook NOTHING = new Outlook(List.of(), List.of());
	}

	/** @param stood the logs that stood when it began */
	private record Hit(BlockPos log, Moment began, Set<BlockPos> stood, SweepDetails sweep, double usualLogs) {
		/** After "Wrong Style" a hit takes less. Those lines come after the message itself, so this is asked again each time. */
		int most() {
			double logs = usualLogs;
			if (sweep != null) {
				for (SweepDetails.Penalty penalty : sweep.penalties()) logs *= 1 + penalty.percent() / 100;
			}
			return Math.max(1, (int) logs);
		}
	}

	private static final int LOG_MS = 100;
	/** The game sees changes 20 times a second, so a log may look a little early. */
	private static final int EARLY_MS = 30;
	/** If the log I clicked goes later than this, another hit took it. */
	private static final long ANSWER_MS = 350;
	/** The Sweep message comes just before the first log goes. */
	private static final long MESSAGE_MS = 160;

	private final Map<BlockPos, Moment> clicks = new HashMap<>();
	private final Map<BlockPos, List<Hit>> hits = new HashMap<>();
	private final Map<TreeType, SweepDetails> sweeps = new HashMap<>();
	private final Supplier<Double> tabSweep;

	/** @param tabSweep my Sweep as the tab list has it, or null. For when Hypixel didn't say it in chat yet */
	RunningHits(Supplier<Double> tabSweep) {
		this.tabSweep = tabSweep;
	}

	/** For another world. */
	void clear() {
		clicks.clear();
		hits.clear();
	}

	void onClick(BlockPos log, Moment now) {
		clicks.values().removeIf(click -> now.msSince(click) > ANSWER_MS);
		clicks.put(log.immutable(), now);
	}

	void onSweep(SweepDetails details) {
		TreeType type = TreeType.fromName(details.treeName());
		if (type != null) sweeps.put(type, details);
	}

	@Override
	public void onSeen(TreeWatcher.Watched tree, Moment now) {
		hits.remove(tree.key());
	}

	@Override
	public void onChanged(TreeWatcher.Watched tree, int before, List<BlockPos> gone, List<BlockPos> back, Moment now) {
		if (tree.left() == 0 || !back.isEmpty()) hits.remove(tree.key());
		if (tree.left() == 0) return;
		for (BlockPos log : gone) {
			Moment click = clicks.remove(log);
			if (click == null || now.msSince(click) > ANSWER_MS) continue;
			Set<BlockPos> stood = new HashSet<>(gone);
			for (BlockPos pos : tree.blocks()) {
				if (tree.stands(pos)) stood.add(pos);
			}
			stood.removeIf(pos -> !isSameWood(tree, log, pos));
			SweepDetails sweep = sweeps.get(tree.tree().type());
			double usual = sweep == null ? atLeast(tree) : sweep.logs();
			if (usual < 1) continue; // It can take anything from 1 to 20 logs, and a wrong guess says "Done" too early.
			boolean isAbout = sweep != null && now.msSince(sweep.at()) <= MESSAGE_MS;
			hits.computeIfAbsent(tree.key(), key -> new ArrayList<>()).add(new Hit(log, now, stood, isAbout ? sweep : null, usual));
		}
	}

	/**
	 * How many logs my next hit takes. A tree that I didn't hit yet is at its toughest.
	 *
	 * @param tree null if we don't see it
	 */
	int nextLogs(TreeType type, TreeWatcher.Watched tree) {
		SweepDetails last = sweeps.get(type);
		Double mine = last == null ? tabSweep.get() : Double.valueOf(last.sweep());
		if (mine == null) return 0;
		return SweepTable.logs(type, mine, last != null && tree != null && isMine(tree) ? last.toughness() : SweepTable.toughness(type));
	}

	/** Without the chat message we don't hear about the wrong order or a throw. Those take half, so count on half. 0 if we don't know. */
	private int atLeast(TreeWatcher.Watched tree) {
		TreeType type = tree.tree().type();
		Double sweep = tabSweep.get();
		return sweep == null ? 0 : SweepTable.logs(type, sweep, SweepTable.toughness(type)) / 2;
	}

	/** Whether I hit this tree since it was whole, and we know how much my hits take. */
	boolean isMine(TreeWatcher.Watched tree) {
		return hits.containsKey(tree.key());
	}

	/** Plays all running hits to their end, on what stands now. */
	Outlook outlook(TreeWatcher.Watched tree, Moment now) {
		List<Hit> mine = hits.get(tree.key());
		if (mine == null) return Outlook.NOTHING;
		List<SweepSpread> spreads = new ArrayList<>();
		List<Integer> left = new ArrayList<>();
		List<BlockPos> hitLogs = new ArrayList<>();
		for (Hit hit : mine) {
			int done = (int) ((now.msSince(hit.began()) + EARLY_MS) / LOG_MS) + 1;
			if (done >= hit.most()) continue;
			// Follow what it has eaten until now. If the next log in its queue still stands, it isn't further than that.
			SweepSpread spread = new SweepSpread(hit.log());
			for (int i = 0; i < done && spread.peek() != null && !tree.stands(spread.peek()); i++) spread.next(hit.stood()::contains);
			spreads.add(spread);
			left.add(hit.most() - done);
			hitLogs.add(hit.log());
		}
		Set<BlockPos> taken = new HashSet<>();
		List<BlockPos> logs = new ArrayList<>();
		List<Long> ms = new ArrayList<>();
		boolean busy = true;
		for (long later = LOG_MS; busy; later += LOG_MS) {
			busy = false;
			for (int i = 0; i < spreads.size(); i++) {
				BlockPos log = left.get(i) == 0 ? null : takeOne(spreads.get(i), hitLogs.get(i), tree, taken);
				if (log == null) continue;
				busy = true;
				left.set(i, left.get(i) - 1);
				logs.add(log);
				ms.add(later);
			}
		}
		return new Outlook(logs, ms);
	}

	private static boolean isSameWood(TreeWatcher.Watched tree, BlockPos hit, BlockPos log) {
		return tree.tree().type().sweepsTogether(tree.tree().blocks().get(hit), tree.tree().blocks().get(log));
	}

	private static BlockPos takeOne(SweepSpread spread, BlockPos hit, TreeWatcher.Watched tree, Set<BlockPos> taken) {
		while (spread.peek() != null) {
			BlockPos log = spread.peek();
			if (!tree.stands(log) || taken.contains(log)) {
				spread.next(pos -> false); // Another hit was faster, and this one doesn't spread from there.
				continue;
			}
			taken.add(log);
			return spread.next(pos -> tree.stands(pos) && !taken.contains(pos) && isSameWood(tree, hit, pos));
		}
		return null;
	}
}
