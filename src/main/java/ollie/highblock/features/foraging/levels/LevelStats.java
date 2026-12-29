package ollie.highblock.features.foraging.levels;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** What I did since my last level up. Saved with the level, so it goes on after a restart. */
class LevelStats {
	private int trees;
	private long savedMs;
	/** Of the clock that started with the game. */
	private long clockMs;
	private Double startWeight;
	/** False until the first level up: before that we didn't see the start. */
	private boolean whole;

	void onTree() {
		trees++;
	}

	/** @param elapsedMs what the clock of this session says */
	void time(long elapsedMs) {
		clockMs = elapsedMs;
	}

	/** Call once the weight is known. */
	void weight(Double now) {
		if (startWeight == null) startWeight = now;
	}

	/** The weight changed without me chopping for it. */
	void shift(double by) {
		if (startWeight != null) startWeight += by;
	}

	/** It was counted in another way, so it can't be compared. */
	void forgetWeight() {
		startWeight = null;
	}

	LevelUpMessage.Stats stats(Double weight, long toNext) {
		return new LevelUpMessage.Stats(trees, chopMs(), whole, weight, weight == null || startWeight == null ? null : weight - startWeight, toNext);
	}

	private long chopMs() {
		return savedMs + clockMs;
	}

	/** After a level up. */
	void restart(Double weight) {
		trees = 0;
		savedMs = -clockMs; // The clock goes on.
		startWeight = weight;
		whole = true;
	}

	JsonObject save() {
		JsonObject json = new JsonObject();
		json.addProperty("trees", trees);
		json.addProperty("chop_ms", chopMs());
		json.addProperty("start_weight", startWeight);
		json.addProperty("whole", whole);
		return json;
	}

	/** @param json null if there is nothing yet */
	static LevelStats load(JsonElement json) {
		LevelStats stats = new LevelStats();
		if (json == null) return stats;
		try {
			JsonObject saved = json.getAsJsonObject();
			int trees = saved.get("trees").getAsInt();
			long ms = saved.get("chop_ms").getAsLong();
			Double weight = saved.get("start_weight").isJsonNull() ? null : saved.get("start_weight").getAsDouble();
			boolean whole = saved.get("whole").getAsBoolean();
			stats.trees = trees;
			stats.savedMs = ms;
			stats.startWeight = weight;
			stats.whole = whole;
		} catch (RuntimeException e) {
			return new LevelStats(); // Damaged: count from here.
		}
		return stats;
	}
}
