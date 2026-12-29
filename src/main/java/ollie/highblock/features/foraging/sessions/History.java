package ollie.highblock.features.foraging.sessions;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** What I did before: past visits to the foraging islands, and rare drops. Works on the lines of my files. */
public final class History {
	/**
	 * One visit.
	 *
	 * @param betweenMs how much of the time I needed to get to the next tree, or 0 if we don't know
	 */
	public record Session(long endMs, String profile, int trees, long choppedMs, long betweenMs, double coins, List<String> drops) {
		double perHour() {
			return coins * 3_600_000 / Math.max(1, choppedMs);
		}

		JsonObject toJson() {
			JsonObject json = new JsonObject();
			json.addProperty("end_ms", endMs);
			json.addProperty("profile", profile);
			json.addProperty("trees", trees);
			json.addProperty("chopped_ms", choppedMs);
			json.addProperty("between_ms", betweenMs);
			json.addProperty("coins", Math.round(coins));
			JsonArray names = new JsonArray();
			drops.forEach(names::add);
			json.add("rare_drops", names);
			return json;
		}

		/** Null for a line that is damaged. */
		static Session from(JsonObject json) {
			try {
				JsonElement profile = json.get("profile");
				return new Session(json.get("end_ms").getAsLong(), profile.isJsonNull() ? null : profile.getAsString(), json.get("trees").getAsInt(), json.get("chopped_ms").getAsLong(),
						json.has("between_ms") ? json.get("between_ms").getAsLong() : 0, // Not in the oldest lines.
						json.get("coins").getAsDouble(), json.getAsJsonArray("rare_drops").asList().stream().map(JsonElement::getAsString).toList());
			} catch (RuntimeException e) {
				return null;
			}
		}
	}

	/** @param treesAfter how many trees I felled since */
	public record Drop(String name, long atMs, int treesAfter) {
	}

	/** A best has to last a while, or one lucky minute would win for ever. */
	private static final long BEST_FROM_MS = 10 * 60_000;
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.ROOT);

	private History() {
	}

	/** @param sessions oldest first */
	static List<String> lines(List<Session> sessions, int last, ZoneId zone, boolean between) {
		if (sessions.isEmpty()) return List.of("No sessions yet. One is saved when you leave the foraging islands.");
		List<String> lines = new ArrayList<>();
		for (Session session : sessions.subList(Math.max(0, sessions.size() - last), sessions.size()).reversed()) lines.add(line(session, zone, between));
		Optional<Session> fastest = sessions.stream().filter(session -> session.choppedMs() >= BEST_FROM_MS).max(Comparator.comparingDouble(Session::perHour));
		fastest.ifPresent(session -> lines.add("Best per hour: " + line(session, zone, between)));
		lines.add("Most trees: " + line(sessions.stream().max(Comparator.comparingInt(Session::trees)).orElseThrow(), zone, between));
		return lines;
	}

	private static String line(Session session, ZoneId zone, boolean between) {
		String way = between && session.betweenMs() > 0 ? ", " + percent(session.betweenMs(), session.choppedMs()) + " between trees" : "";
		return String.format(Locale.ROOT, "%s: %,d trees in %dm, %s coins (%s/h)", day(session.endMs(), zone), session.trees(), Math.round(session.choppedMs() / 60_000.0),
				shorten(session.coins()), shorten(session.perHour())) + way;
	}

	public static String percent(long part, long all) {
		return Math.min(100, Math.round(part * 100.0 / Math.max(1, all))) + "%";
	}

	static String day(long ms, ZoneId zone) {
		return DAY.format(Instant.ofEpochMilli(ms).atZone(zone));
	}

	public static String shorten(double coins) {
		return coins >= 1e6 ? String.format(Locale.ROOT, "%.1fM", coins / 1e6) : String.format(Locale.ROOT, "%.0fk", coins / 1e3);
	}

	/** Midnight in New York, where Hypixel's day starts. */
	static long dayStart(long nowMs) {
		ZoneId newYork = ZoneId.of("America/New_York");
		return Instant.ofEpochMilli(nowMs).atZone(newYork).toLocalDate().atStartOfDay(newYork).toInstant().toEpochMilli();
	}
}
