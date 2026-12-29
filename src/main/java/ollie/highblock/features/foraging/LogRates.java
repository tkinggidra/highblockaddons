package ollie.highblock.features.foraging;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * How many logs one block of a tree gives me. Fortune decides that, but the game doesn't always tell us my fortune.
 * So we measure it: the logs that came into my sacks, divided by the blocks I chopped in the same time.
 *
 * A sacks message covers up to 30 seconds and can end in the middle of a tree. So messages that follow each other are
 * added up into one stretch, and a stretch only counts if every tree in it was felled completely within it.
 */
public class LogRates {
	/** One stretch of chopping. */
	private record Stretch(double blocks, double estimated, double sacks, int messages) {
		double logsPerBlock() {
			return sacks / blocks;
		}
	}

	/** Logs from trees and from sacks over the same stretches. */
	public record Check(double estimated, double sacks, int messages) {
		public double differencePercent() {
			return (estimated / sacks - 1) * 100;
		}
	}

	private static final int MAX_WINDOW_S = 30;
	private static final long SAME_STRETCH_MS = 35 * 1000;
	/** Messages come a moment after the logs. */
	private static final long SLACK_MS = 2500;
	/** Only recent ones, so a better axe shows soon. */
	private static final int STRETCHES = 15;
	/** That would be 9,900 fortune. More means that some trees are missing. */
	private static final int MOST_LOGS_PER_BLOCK = 100;
	private static final int KEEP_LINES = 600;
	/** Fortune that is further off than this is old, or about other gear. */
	private static final double FORTUNE_MAY_DIFFER = 0.05;

	private final ToDoubleFunction<TreeType> averageSize;
	private final Deque<JsonObject> chops = new ArrayDeque<>();
	private final Deque<JsonObject> sacks = new ArrayDeque<>();
	private final Map<TreeType, List<Stretch>> stretches = new EnumMap<>(TreeType.class);

	/** @param averageSize of the trees I know of one wood, or 0 if there are none */
	public LogRates(ToDoubleFunction<TreeType> averageSize) {
		this.averageSize = averageSize;
	}

	public void clear() {
		chops.clear();
		sacks.clear();
		stretches.clear();
	}

	/** @param line from chops.jsonl */
	public void addChop(JsonObject line) {
		add(chops, line);
	}

	/** @param line from logs.jsonl */
	public void addSacks(JsonObject line) {
		add(sacks, line);
	}

	private void add(Deque<JsonObject> lines, JsonObject line) {
		lines.add(line);
		if (lines.size() > KEEP_LINES) lines.remove();
		stretches.clear();
	}

	/** The latest trees of one wood, oldest first. */
	public List<JsonObject> lastChops(TreeType type, int count) {
		List<JsonObject> found = chops.stream().filter(line -> type.key().equals(text(line, "tree_type"))).toList();
		return found.subList(Math.max(0, found.size() - count), found.size());
	}

	/** Logs per block, or null if we haven't seen enough yet. The middle value, so one odd stretch changes nothing. */
	public Double measured(TreeType type) {
		List<Double> rates = stretches(type).stream().map(Stretch::logsPerBlock).sorted().toList();
		if (rates.isEmpty()) return null;
		int middle = rates.size() / 2;
		return rates.size() % 2 == 1 ? rates.get(middle) : Double.valueOf((rates.get(middle - 1) + rates.get(middle)) / 2);
	}

	/** @param fortune my Foraging Fortune plus that of this wood, or null if we don't know both */
	public Double logsPerBlock(TreeType type, Double fortune) {
		Double measured = measured(type);
		if (fortune == null) return measured;
		double expected = 1 + fortune / 100;
		boolean agrees = measured == null || Math.abs(expected / measured - 1) <= FORTUNE_MAY_DIFFER;
		return agrees ? Double.valueOf(expected) : measured;
	}

	/** The blocks I chopped: tree size x cut percent. Null if we don't know how much I cut. */
	public Double blocks(TreeType type, JsonObject chop) {
		Double cut = number(chop, "cut_percent");
		Double size = number(chop, "tree_size");
		if (size == null) size = averageSize.applyAsDouble(type);
		return cut == null || size <= 0 ? null : Double.valueOf(size * cut / 100);
	}

	/** Null if there is nothing to compare yet: lines from before 0.0.10 don't say how many logs we expected. */
	public Check check(TreeType type) {
		List<Stretch> all = stretches(type).stream().filter(stretch -> !Double.isNaN(stretch.estimated())).toList();
		if (all.isEmpty()) return null;
		return new Check(all.stream().mapToDouble(Stretch::estimated).sum(), all.stream().mapToDouble(Stretch::sacks).sum(),
				all.stream().mapToInt(Stretch::messages).sum());
	}

	private List<Stretch> stretches(TreeType type) {
		return stretches.computeIfAbsent(type, this::findStretches);
	}

	private List<Stretch> findStretches(TreeType type) {
		List<Stretch> found = new ArrayList<>();
		List<JsonObject> together = new ArrayList<>();
		JsonObject before = null; // The message before this stretch.
		for (JsonObject line : sacks) {
			JsonObject last = together.isEmpty() ? null : together.getLast();
			if (last != null && (at(line) - at(last) > SAME_STRETCH_MS || window(last) < MAX_WINDOW_S)) {
				addStretch(type, before, together, found);
				before = last;
				together = new ArrayList<>();
			}
			together.add(line);
		}
		if (!together.isEmpty()) addStretch(type, before, together, found);
		return found.size() <= STRETCHES ? found : found.subList(found.size() - STRETCHES, found.size());
	}

	private void addStretch(TreeType type, JsonObject before, List<JsonObject> messages, List<Stretch> found) {
		long start = at(messages.getFirst()) - window(messages.getFirst()) * 1000L;
		if (before != null) start = Math.max(start, at(before));
		long end = at(messages.getLast());

		double logs = 0;
		for (JsonObject message : messages) {
			// I sold logs or took some out in between, so we can't see how many came in.
			if (message.has("took_out") && message.getAsJsonArray("took_out").asList().stream()
					.anyMatch(wood -> wood.getAsString().equals(type.key()))) return;
			logs += loose(type, message.getAsJsonObject("logs"));
		}

		double blocks = 0;
		double estimated = 0;
		for (JsonObject chop : chops) {
			if (!type.key().equals(text(chop, "tree_type"))) continue;
			Double gift = number(chop, "gift_ms");
			Double hit = number(chop, "first_hit_ms");
			if (gift == null || gift < start + 1000 || (hit == null ? gift : hit) > end - 1000) continue;
			boolean complete = hit != null && hit >= start - SLACK_MS && gift <= end + SLACK_MS;
			Double size = number(chop, "tree_size");
			Double cut = number(chop, "cut_percent");
			// What a tree gives when others help isn't certain, so we only measure on whole ones.
			if (!complete || size == null || cut == null || cut < 100) return;
			blocks += size;
			Double logsThen = number(chop, "estimated_logs");
			estimated += logsThen == null ? Double.NaN : logsThen;
		}
		if (blocks == 0) return;
		Stretch stretch = new Stretch(blocks, estimated, logs, messages.size());
		if (stretch.logsPerBlock() >= 1 && stretch.logsPerBlock() <= MOST_LOGS_PER_BLOCK) found.add(stretch);
	}

	/** Enchanted logs count as the 160 they were pressed from. */
	static double loose(TreeType type, JsonObject logs) {
		Double plain = number(logs, type.logName());
		Double enchanted = number(logs, type.enchantedLogName());
		return (plain == null ? 0 : plain) + (enchanted == null ? 0 : enchanted * TreeType.LOGS_PER_ENCHANTED);
	}

	private static long at(JsonObject line) {
		return line.get("at_ms").getAsLong();
	}

	/** Lines from before 0.0.10 don't say how far back the message looked. */
	private static int window(JsonObject line) {
		Double seconds = number(line, "window_s");
		return seconds == null ? MAX_WINDOW_S : seconds.intValue();
	}

	private static String text(JsonObject json, String key) {
		JsonElement value = json.get(key);
		return value == null || value.isJsonNull() ? null : value.getAsString();
	}

	/** Null if it is missing. */
	static Double number(JsonObject json, String key) {
		JsonElement value = json.get(key);
		return value == null || value.isJsonNull() ? null : value.getAsDouble();
	}
}
