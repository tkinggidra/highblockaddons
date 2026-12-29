package ollie.highblock.features.foraging.helpers;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** More alerts at once. */
class AlertQueueTest {
	private final AlertQueue<String> queue = new AlertQueue<>();

	private void add(String text, int rank, long now) {
		queue.add(text, text, rank, now);
	}

	private String at(long now) {
		AlertQueue.Now<String> shown = queue.now(now);
		return shown == null ? null : shown.text();
	}

	/** Everything that shows from now on, in order. */
	private List<String> all(long from) {
		List<String> seen = new ArrayList<>();
		for (long now = from; now < from + 60_000; now += 50) {
			String text = at(now);
			if (text != null && (seen.isEmpty() || !seen.getLast().equals(text))) seen.add(text);
		}
		assertNull(at(from + 60_000));
		return seen;
	}

	@Test
	void showsOneForAWhile() {
		add("Beacon", 1, 0);
		assertEquals("Beacon", at(AlertQueue.SHOW_MS - 1));
		assertNull(at(AlertQueue.SHOW_MS));
	}

	@Test
	void theRarestOfOneMomentGoesFirst() {
		add("TIMBER", 0, 0);
		add("Shard", 5, 0);
		add("Mango Dye", 8, 10);
		add("Queen Bee", 2, 10);
		assertEquals(List.of("Mango Dye", "Shard", "Queen Bee"), all(10), "and TIMBER is old by then");
	}

	@Test
	void doesNotCutOffWhatIAmReading() {
		add("Queen Bee", 2, 0);
		add("Mango Dye", 8, 1_000);
		assertEquals("Queen Bee", at(1_100));
		assertEquals("Mango Dye", at(AlertQueue.SHORT_MS));
	}

	@Test
	void neverPilesUp() {
		for (int i = 0; i < 60; i++) add("Drop " + i, i % 9, 0);
		assertTrue(all(0).size() <= AlertQueue.MOST_WAITING + 1);
		for (int i = 0; i < 60; i++) add("TIMBER", 0, 100_000 + i);
		assertEquals(List.of("TIMBER"), all(100_060));
	}
}
