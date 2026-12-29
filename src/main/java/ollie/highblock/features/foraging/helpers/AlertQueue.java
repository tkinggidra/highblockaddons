package ollie.highblock.features.foraging.helpers;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Which alert shows, when there are more at once: one after another, the rarest first. */
class AlertQueue<T> {
	static final long SHOW_MS = 3_500;
	/** While others wait. */
	static final long SHORT_MS = 1_800;
	/** This soon after the last one it came at the same moment, so then the rarest still goes first. */
	private static final long SAME_MOMENT_MS = 300;
	/** The least important one is only worth telling right away. */
	private static final long STALE_MS = 4_000;
	static final int MOST_WAITING = 4;

	private record One<T>(T what, String text, int rank, long since) {
	}

	/** @param leftMs how long it still shows */
	record Now<T>(T what, String text, long leftMs) {
	}

	private final List<One<T>> waiting = new ArrayList<>();
	private One<T> current;
	private long shownSince;

	/** @param rank higher is rarer, and 0 is what happens all the time */
	void add(T what, String text, int rank, long now) {
		look(now);
		if (current != null && current.text().equals(text)) {
			if (waiting.isEmpty()) shownSince = now;
			return;
		}
		if (waiting.stream().anyMatch(one -> one.text().equals(text))) return;
		One<T> added = new One<>(what, text, rank, now);
		if (current != null && rank > current.rank() && now - shownSince < SAME_MOMENT_MS) {
			waiting.addFirst(current);
			current = added;
			shownSince = now;
		} else {
			waiting.add(added);
		}
		waiting.sort(Comparator.comparingInt((One<T> one) -> one.rank()).reversed()); // Equal ones stay in order.
		while (waiting.size() > MOST_WAITING) waiting.removeLast();
		look(now);
	}

	private long left(long now) {
		return (waiting.isEmpty() ? SHOW_MS : SHORT_MS) - (now - shownSince);
	}

	private void look(long now) {
		waiting.removeIf(one -> one.rank() == 0 && now - one.since() > STALE_MS);
		if (current != null && left(now) > 0) return;
		current = waiting.isEmpty() ? null : waiting.removeFirst();
		shownSince = now;
	}

	/** Or null. */
	Now<T> now(long now) {
		look(now);
		return current == null ? null : new Now<>(current.what(), current.text(), left(now));
	}
}
