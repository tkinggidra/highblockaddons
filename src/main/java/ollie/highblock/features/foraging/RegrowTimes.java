package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.google.gson.JsonObject;

/**
 * How long trees take to grow back. Hypixel doesn't say, so this is learned: each time we see a tree fall and come back,
 * that is one measurement.
 */
class RegrowTimes {
	/** @param sure whether the measurements agree well enough to show it as exact */
	record Estimate(long ms, boolean sure) {
	}

	private record Measured(TreeType type, int size, long ms) {
	}

	/** Outside of this something else happened, like a lobby that hung. */
	private static final long LEAST_MS = 3_000;
	private static final long MOST_MS = 15 * 60_000;
	private static final int LATEST = 15;
	private static final int ENOUGH = 4;
	private static final long AGREE_MS = 1_500;
	/** Trees this close in size count as the same size. */
	private static final double SAME_SIZE = 0.2;

	/** Logs and milliseconds, from 68 figs that came back on Hypixel. Only until I have my own. */
	private static final int[][] USUAL_FIGS = {{105, 39_500}, {196, 45_500}, {310, 49_500}};

	private final List<Measured> measured = new ArrayList<>();
	private final Consumer<JsonObject> save;

	/** @param lines what was measured before */
	RegrowTimes(List<JsonObject> lines, Consumer<JsonObject> save) {
		this.save = save;
		for (JsonObject line : lines) {
			Double size = number(line, "tree_size");
			Double ms = number(line, "regrow_ms");
			TreeType type = line.has("tree_type") && line.get("tree_type").isJsonPrimitive() ? TreeType.fromName(line.get("tree_type").getAsString()) : null;
			if (type != null && size != null && ms != null) measured.add(new Measured(type, size.intValue(), ms.longValue()));
		}
	}

	private static Double number(JsonObject line, String key) {
		return line.has(key) && line.get(key).isJsonPrimitive() && line.getAsJsonPrimitive(key).isNumber() ? line.get(key).getAsDouble() : null;
	}

	void add(TreeType type, int size, long ms, long epochMs) {
		if (ms < LEAST_MS || ms > MOST_MS) return;
		measured.add(new Measured(type, size, ms));
		JsonObject line = new JsonObject();
		line.addProperty("at_ms", epochMs);
		line.addProperty("tree_type", type.key());
		line.addProperty("tree_size", size);
		line.addProperty("regrow_ms", ms);
		save.accept(line);
	}

	/** In between what was measured on Hypixel. */
	private static long usualFig(int size) {
		int[] first = USUAL_FIGS[0];
		if (size <= first[0]) return first[1];
		for (int[] next : USUAL_FIGS) {
			if (size <= next[0]) return first[1] + (long) (next[1] - first[1]) * (size - first[0]) / Math.max(1, next[0] - first[0]);
			first = next;
		}
		return first[1];
	}

	/** Null if we never saw a tree of this wood come back. Trees of the same size count first, in case size matters. */
	Estimate estimate(TreeType type, int size) {
		List<Long> all = new ArrayList<>();
		List<Long> sameSize = new ArrayList<>();
		for (Measured one : measured) {
			if (one.type() != type) continue;
			all.add(one.ms());
			if (Math.abs(one.size() - size) <= size * SAME_SIZE) sameSize.add(one.ms());
		}
		if (sameSize.isEmpty() && type == TreeType.FIG) return new Estimate(usualFig(size), false);
		List<Long> use = sameSize.isEmpty() ? all : sameSize;
		if (use.isEmpty()) return null;
		List<Long> latest = use.subList(Math.max(0, use.size() - LATEST), use.size()).stream().sorted().toList();
		long middle = latest.get(latest.size() / 2);
		// One odd measurement shouldn't spoil it, so 4 in 5 have to agree.
		long agree = latest.stream().filter(ms -> Math.abs(ms - middle) <= AGREE_MS).count();
		return new Estimate(middle, !sameSize.isEmpty() && latest.size() >= ENOUGH && agree >= latest.size() * 0.8);
	}
}
