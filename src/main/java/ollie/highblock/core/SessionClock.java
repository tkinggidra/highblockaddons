package ollie.highblock.core;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/** How long I have been chopping. It starts at my first hit, and stands still when I haven't hit a tree for a while. */
public class SessionClock {
	/** Trees per minute looks back this far, so it reacts when I speed up or slow down. */
	static final long TPM_WINDOW_MS = 5 * 60 * 1000;

	private final LongSupplier pauseAfterMs;
	private Moment lastHit;
	/** The time up to the last hit. */
	private long countedMs;
	/** What the clock said at each tree, for those still in the window. */
	private final List<Long> trees = new ArrayList<>();

	/** @param pauseAfterMs how long without a hit until it stands still. Asked each time, since it is a setting */
	public SessionClock(LongSupplier pauseAfterMs) {
		this.pauseAfterMs = pauseAfterMs;
	}

	public void hit(Moment now) {
		countedMs = elapsedMs(now);
		lastHit = now;
	}

	public long elapsedMs(Moment now) {
		return lastHit == null ? 0 : countedMs + Math.min(pauseAfterMs.getAsLong(), now.msSince(lastHit));
	}

	public boolean isPaused(Moment now) {
		return lastHit == null || now.msSince(lastHit) >= pauseAfterMs.getAsLong();
	}

	public void treeFelled(Moment now) {
		trees.add(elapsedMs(now));
	}

	public double treesPerMinute(Moment now) {
		long elapsed = elapsedMs(now);
		trees.removeIf(at -> at < elapsed - TPM_WINDOW_MS);
		return elapsed < 1000 ? 0 : trees.size() * 60_000.0 / Math.min(elapsed, TPM_WINDOW_MS);
	}
}
