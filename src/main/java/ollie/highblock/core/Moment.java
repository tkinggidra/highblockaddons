package ollie.highblock.core;

/**
 * One point in time, on two clocks. The wall clock says when something happened, but the computer may adjust it
 * at any time. nanoTime never jumps, but means nothing by itself. So: epochMs for "when", nanos for "how long".
 */
public record Moment(long epochMs, long nanos) {
	public static Moment now() {
		return new Moment(System.currentTimeMillis(), System.nanoTime());
	}

	/** Negative when this moment is before the other one. */
	public long msSince(Moment earlier) {
		return Math.round((nanos - earlier.nanos) / 1_000_000.0);
	}
}
