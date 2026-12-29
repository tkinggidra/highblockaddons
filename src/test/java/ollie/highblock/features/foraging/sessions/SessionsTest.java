package ollie.highblock.features.foraging.sessions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import ollie.highblock.core.JsonLines;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SessionsTest {
	private static JsonObject chop(long at, String profile, String drops) {
		return JsonParser.parseString("{\"tree_type\":\"fig\",\"gift_ms\":" + at + ",\"profile\":" + profile + ",\"travel_ms\":1500,\"bonus_drops\":[" + drops + "]}").getAsJsonObject();
	}

	@Test
	void theDayStartsAtMidnightInNewYork() {
		assertEquals(Instant.parse("2026-12-28T05:00:00Z").toEpochMilli(), History.dayStart(Instant.parse("2026-12-28T15:00:00Z").toEpochMilli()));
		assertEquals(Instant.parse("2026-12-27T05:00:00Z").toEpochMilli(), History.dayStart(Instant.parse("2026-12-28T04:59:00Z").toEpochMilli()));
	}

	@Test
	void countsOnlyTodayAndMyProfile() {
		assertEquals(1, Sessions.countSince(List.of(chop(50, "\"Papaya\"", ""), chop(150, "\"Papaya\"", ""), chop(150, "\"Grapes\"", ""), chop(150, "null", "")), 100, "Papaya"));
	}

	@Test
	void sessionsAreReadBack(@TempDir Path folder) {
		JsonLines file = new JsonLines(folder.resolve("sessions.jsonl"));
		History.Session session = new History.Session(1_000, "Papaya", 120, 1_800_000, 450_000, 5_000_000, List.of("Signal Enhancer"));
		file.append(session.toJson());
		assertEquals(session, History.Session.from(file.readAll().getFirst()));
		assertNull(History.Session.from(new JsonObject()));
		JsonObject old = session.toJson();
		old.remove("between_ms"); // As 0.0.21 wrote it.
		assertEquals(0, History.Session.from(old).betweenMs());
	}

	@Test
	void showsTheBest() {
		// The first is faster, but far too short to be a best.
		History.Session lucky = new History.Session(0, "Papaya", 3, 60_000, 0, 32_000_000, List.of());
		History.Session good = new History.Session(3_600_000, "Papaya", 200, 1_800_000, 450_000, 6_000_000, List.of());
		List<String> lines = History.lines(List.of(lucky, good), 5, ZoneOffset.UTC, true);
		assertEquals("1 Jan 01:00: 200 trees in 30m, 6.0M coins (12.0M/h), 25% between trees", lines.getFirst());
		assertTrue(lines.contains("Best per hour: " + lines.getFirst()));
	}

	@Test
	void dropsSayHowManyTreesAgo() {
		String rare = "{\"name\":\"Signal Enhancer\",\"chance_percent\":0.4}", common = "{\"name\":\"Vinesap\",\"chance_percent\":20}";
		List<History.Drop> drops = Sessions.drops(List.of(chop(1, "\"Papaya\"", rare), chop(2, "\"Papaya\"", common), chop(3, "\"Other\"", rare), chop(4, "\"Papaya\"", "")), "Papaya");
		assertEquals(List.of(new History.Drop("Signal Enhancer", 1, 2)), drops);
	}
}
