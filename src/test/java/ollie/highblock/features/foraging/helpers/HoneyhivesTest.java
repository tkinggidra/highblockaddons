package ollie.highblock.features.foraging.helpers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class HoneyhivesTest {
	private static final long MINUTE = 60_000;
	private static final long START = 1_000_000_000L;
	private final Honeyhives hives = new Honeyhives();

	@Test
	void leadsPastTheReadyOnesInTheOrderOfTheLoop() {
		BlockPos atTheThird = hives.listed().get(2);
		assertEquals(2, hives.next(atTheThird, START), "starts at the closest");
		assertEquals(2, hives.next(hives.listed().get(9), START), "changed its mind on the way");
		hives.onSeen(3, Honeyhives.Seen.EMPTY, START);
		hives.onLooted(atTheThird, START);
		assertEquals(4, hives.next(atTheThird, START), "the fourth isn't ready");
		for (int i = 0; i < hives.size(); i++) hives.onSeen(i, Honeyhives.Seen.EMPTY, START);
		assertEquals(-1, hives.next(atTheThird, START));
	}

	@Test
	void countsDownAndSaysOnceWhenAllAreBack() {
		assertFalse(hives.allJustBack(START), "nothing to wait for yet");
		hives.onSeen(0, Honeyhives.Seen.READY, START);
		hives.onSeen(0, Honeyhives.Seen.EMPTY, START);
		assertEquals(60 * MINUTE, hives.waitMs(0, START));
		assertFalse(hives.isAbout(0));
		hives.onSeen(1, Honeyhives.Seen.EMPTY, START);
		assertTrue(hives.isAbout(1), "it was empty before we came");
		hives.onSeen(0, Honeyhives.Seen.EMPTY, START + 5 * MINUTE);
		assertEquals(55 * MINUTE, hives.waitMs(0, START + 5 * MINUTE), "started again by looking at it");
		assertFalse(hives.allJustBack(START + 59 * MINUTE));
		assertTrue(hives.allJustBack(START + 60 * MINUTE));
		assertFalse(hives.allJustBack(START + 61 * MINUTE));
		assertEquals(19, hives.ready(START + 61 * MINUTE));
	}

	@Test
	void learnsTheBeekeeperPerkButNotFromTheQueenBee() {
		hives.onLooted(hives.listed().getFirst(), START);
		hives.onQueenBee();
		assertEquals(0, hives.waitMs(0, START));
		hives.onSeen(0, Honeyhives.Seen.READY, START + MINUTE);
		hives.onSeen(0, Honeyhives.Seen.EMPTY, START + MINUTE);
		assertEquals(60 * MINUTE, hives.waitMs(0, START + MINUTE));
		hives.onSeen(0, Honeyhives.Seen.READY, START + 50 * MINUTE);
		hives.onSeen(0, Honeyhives.Seen.EMPTY, START + 50 * MINUTE);
		assertEquals(48 * MINUTE, hives.waitMs(0, START + 50 * MINUTE));
	}

	@Test
	void usesTheRealPlacesOfTheNests() {
		BlockPos first = hives.listed().get(0), second = hives.listed().get(1);
		BlockPos movedFirst = first.offset(-1, 1, 0), stranger = first.offset(30, 0, 0);
		List<BlockPos> unknown = hives.place(List.of(stranger, second, movedFirst), List.of(0, 1, 2));
		assertEquals(List.of(stranger), unknown);
		assertEquals(movedFirst, hives.blocks().get(0));
		assertEquals(second, hives.blocks().get(1));
		assertNull(hives.blocks().get(2), "we looked, and there is none");
		assertEquals(hives.listed().get(3), hives.blocks().get(3), "not looked at yet");
		assertEquals(18, hives.existing());
		assertEquals(3, hives.next(hives.listed().get(2), START));
	}

	@Test
	void remembersTheTimers() {
		hives.onSeen(0, Honeyhives.Seen.READY, START);
		hives.onSeen(0, Honeyhives.Seen.EMPTY, START);
		hives.onSeen(5, Honeyhives.Seen.EMPTY, START);
		JsonObject saved = JsonParser.parseString(hives.save().toString()).getAsJsonObject();
		Honeyhives again = Honeyhives.load(saved, START + 10 * MINUTE);
		assertEquals(50 * MINUTE, again.waitMs(0, START + 10 * MINUTE));
		assertTrue(again.isAbout(5));
		assertEquals(saved, again.save());
		assertFalse(Honeyhives.load(saved, START + 90 * MINUTE).allJustBack(START + 90 * MINUTE), "old news");
	}

	@Test
	void aDamagedFileIsNoProblem() {
		for (String text : List.of("{}", "{\"waiting\":5}", "{\"waiting\":[{}]}", "{\"waiting\":[{\"hive\":[1,2,3],\"emptied_ms\":5}]}", "{\"beekeeper\":[]}")) {
			assertEquals(19, Honeyhives.load(JsonParser.parseString(text).getAsJsonObject(), START).ready(START), text);
		}
	}

	@Test
	void writesTimesShort() {
		assertEquals("42m", HiveGuide.text(41 * MINUTE + 1, false));
		assertEquals("< 60m", HiveGuide.text(60 * MINUTE, true));
		assertEquals("9s", HiveGuide.text(8_100, false));
	}
}
