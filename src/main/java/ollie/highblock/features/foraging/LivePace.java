package ollie.highblock.features.foraging;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.LongSupplier;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ollie.highblock.core.ModLog;
import ollie.highblock.core.Moment;
import ollie.highblock.core.SessionClock;

/** How fast I am right now: trees per minute and coins per hour over the last 5 minutes of chopping, and my best ever. */
class LivePace {
	record Pace(double treesPerMinute, double coinsPerHour) {
	}

	private record Felled(long clockMs, double coins) {
	}

	private static final long WINDOW_MS = 5 * 60_000;
	/** Before that, one tree more or less changes it too much. */
	private static final long LEAST_MS = 60_000;

	private final Path bestFile;
	private final SessionClock clock;
	private final Deque<Felled> trees = new ArrayDeque<>();
	private Pace best;

	/** @param bestFile keeps my best pace for next time */
	LivePace(Path bestFile, LongSupplier pauseAfterMs) {
		this.bestFile = bestFile;
		clock = new SessionClock(pauseAfterMs);
		best = readBest();
	}

	void onHit(Moment now) {
		clock.hit(now);
	}

	/** @param coins without rare drops: one dye would make every other pace look like nothing */
	void onTree(double coins, Moment now) {
		trees.add(new Felled(clock.elapsedMs(now), coins));
		if (clock.elapsedMs(now) < WINDOW_MS) return; // A best has to last the full 5 minutes.
		Pace pace = now(now);
		if (best != null && pace.coinsPerHour() <= best.coinsPerHour()) return;
		best = pace;
		saveBest(now);
	}

	/** Null in the first minute or without a tree. It stands still while I'm not chopping. */
	Pace now(Moment now) {
		long elapsed = clock.elapsedMs(now);
		while (!trees.isEmpty() && trees.peek().clockMs() < elapsed - WINDOW_MS) trees.remove();
		if (elapsed < LEAST_MS || trees.isEmpty()) return null;
		double minutes = Math.min(elapsed, WINDOW_MS) / 60_000.0;
		return new Pace(trees.size() / minutes, trees.stream().mapToDouble(Felled::coins).sum() / minutes * 60);
	}

	/** Null if there is none yet. */
	Pace best() {
		return best;
	}

	boolean isPaused(Moment now) {
		return clock.isPaused(now);
	}

	private Pace readBest() {
		if (!Files.exists(bestFile)) return null;
		try {
			JsonObject json = JsonParser.parseString(Files.readString(bestFile)).getAsJsonObject();
			return new Pace(json.get("trees_per_minute").getAsDouble(), json.get("coins_per_hour").getAsDouble());
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.warn("Could not read {}", bestFile, e);
			return null;
		}
	}

	private void saveBest(Moment now) {
		JsonObject json = new JsonObject();
		json.addProperty("at_ms", now.epochMs());
		json.addProperty("trees_per_minute", best.treesPerMinute());
		json.addProperty("coins_per_hour", best.coinsPerHour());
		try {
			Files.createDirectories(bestFile.getParent());
			Files.writeString(bestFile, json.toString());
		} catch (IOException e) {
			ModLog.LOGGER.error("Could not save {}", bestFile, e);
		}
	}
}
