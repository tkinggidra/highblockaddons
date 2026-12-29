package ollie.highblock.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Runs one part of the mod so that a mistake in it stays small. Without this, one line that Hypixel words differently
 * could close the game, or throw me off the server. Now only that part does nothing for a moment, and the log says why.
 */
public final class Guard {
	/** What went wrong, by part. Each is logged once: some parts run for every frame. */
	private static final Map<String, RuntimeException> PROBLEMS = new ConcurrentHashMap<>();

	private Guard() {
	}

	/** @param part a few words for the log */
	public static void run(String part, Runnable what) {
		ask(part, null, () -> {
			what.run();
			return null;
		});
	}

	/** @param otherwise the answer when it goes wrong */
	public static <T> T ask(String part, T otherwise, Supplier<T> what) {
		try {
			return what.get();
		} catch (RuntimeException e) {
			if (PROBLEMS.putIfAbsent(part, e) == null) ModLog.LOGGER.error("Something went wrong with {}. The rest goes on, and this is only logged once", part, e);
			return otherwise;
		}
	}

	/** For the tests: what went wrong so far. A test must not pass because we caught its mistake. */
	public static Map<String, RuntimeException> problems() {
		return PROBLEMS;
	}
}
