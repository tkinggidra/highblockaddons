package ollie.highblock.features.foraging.insights;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import ollie.highblock.features.foraging.TreeType;
import ollie.highblock.features.foraging.sessions.Sessions;

/** Where the time of my last trees of one wood went. */
public final class TimeLost {
	private static final int TREES = 100;
	private static final String STYLE = "Wrong Style";

	private TimeLost() {
	}

	/**
	 * @param chops chops.jsonl
	 * @param done  done.jsonl: what I did after the mod said a tree was done
	 */
	public static List<String> lines(List<JsonObject> chops, List<JsonObject> done) {
		List<String> lines = new ArrayList<>();
		for (TreeType type : TreeType.values()) {
			if (type.givesGifts()) add(lines, type, last(chops, type), last(done, type));
		}
		return lines.isEmpty() ? List.of("Chop a few trees first.") : lines;
	}

	private static List<JsonObject> last(List<JsonObject> all, TreeType type) {
		List<JsonObject> mine = all.stream().filter(line -> TreeType.fromLine(line).orElse(null) == type).toList();
		return mine.subList(Math.max(0, mine.size() - TREES), mine.size());
	}

	private static void add(List<String> lines, TreeType type, List<JsonObject> chops, List<JsonObject> done) {
		long way = 0, chop = 0, wait = 0;
		int timed = 0, sweeps = 0, wrong = 0;
		for (JsonObject line : chops) {
			for (JsonElement sweep : line.has("sweeps") && line.get("sweeps").isJsonArray() ? line.getAsJsonArray("sweeps") : new com.google.gson.JsonArray()) {
				sweeps++;
				for (JsonElement penalty : sweep.getAsJsonObject().getAsJsonArray("penalties")) {
					if (penalty.getAsJsonObject().get("name").getAsString().equals(STYLE)) wrong++;
				}
			}
			if (!Lines.has(line, "hands_on_ms") || !Lines.has(line, "last_hit_to_gift_ms")) continue;
			timed++;
			way += Sessions.wayMs(line);
			chop += line.get("hands_on_ms").getAsLong();
			wait += Math.max(0, line.get("last_hit_to_gift_ms").getAsLong());
		}
		if (timed == 0) return;
		lines.add(String.format(Locale.ROOT, "%s, last %d: %.1fs chopping, %.1fs waiting, %.1fs to the next", type.displayName(), timed, chop / 1000.0 / timed, wait / 1000.0 / timed, way / 1000.0 / timed));
		if (wrong > 0) lines.add(String.format(Locale.ROOT, "  %d of %d sweeps cut half as much (wrong part first)", wrong, sweeps));
		long again = done.stream().filter(line -> Lines.has(line, "ending") && line.get("ending").getAsString().equals("helped")).count();
		if (again > 0) lines.add(String.format(Locale.ROOT, "  hit again after it was done: %d of %d trees", again, done.size()));
	}
}
