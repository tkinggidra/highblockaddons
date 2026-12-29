package ollie.highblock.features.foraging.levels;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import ollie.highblock.features.foraging.TreeType;

import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

class ForagingWeightTest {
	private static final Map<TreeType, Double> LOGS;

	static {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap(); // Tree types know their blocks.
		LOGS = Map.of(TreeType.FIG, 1_000_000.0, TreeType.MANGROVE, 550_000.0, TreeType.HELIX, 420_000.0);
	}

	@Test
	void logsAreTheMainPart() {
		ForagingWeight.Score score = ForagingWeight.of(LOGS, Map.of(), type -> null);
		assertEquals(30, score.total(), 1e-9, "the same time in each wood gives the same");
		assertEquals(0, score.known());
		assertNull(ForagingWeight.of(Map.of(TreeType.FIG, 1_000_000.0), Map.of(), type -> null), "without mangroves it would be far off");
		assertEquals("mangrove, helix", ForagingWeight.missing(Map.of(TreeType.FIG, 1.0)));
		assertEquals("open mangrove collection", ForagingWeight.toOpen(Map.of(TreeType.FIG, 1.0, TreeType.HELIX, 1.0)));
		assertEquals("open 3 collections", ForagingWeight.toOpen(Map.of()));
	}

	@Test
	void bestsStopAtTheTopPace() {
		assertEquals(55, ForagingWeight.best(TreeType.FIG, 550_000), 1e-9);
		assertEquals(ForagingWeight.BEST_POINTS, ForagingWeight.best(TreeType.HELIX, 99_000_000));
		for (TreeType type : ForagingWeight.WOODS) assertTrue(ForagingWeight.best(type, 100_000) < 25, "Hypixel's own 100,000 is far too easy");
	}

	@Test
	void addsAllParts() {
		ForagingWeight.Score score = ForagingWeight.of(LOGS, Map.of(TreeType.FIG, 550_000L), type -> type == TreeType.HELIX ? null : type == TreeType.FIG);
		assertEquals(30 + 55 + 10, score.total(), 1e-9);
		assertEquals(3, score.known(), "one best, and the milestones of two woods");
	}

	@Test
	void saysWhatItCouldNotRead() {
		Map<TreeType, Long> bests = Map.of(TreeType.FIG, 550_000L);
		String text = String.join("\n", ForagingWeight.lines(LOGS, bests, ForagingWeight.of(LOGS, bests, type -> type == TreeType.FIG ? true : null)));
		assertTrue(text.contains("Fig contest best: 55.00 of 100 (550,000 logs, all points at 1,000,000)"), text);
		assertTrue(text.contains("Mangrove contest best: not read yet, open the menu of Agatha"), text);
		assertTrue(text.contains("Fig milestones: 10 of 10"), text);
		assertTrue(text.contains("Helix logs: 10.00 (420,000 logs)"), text);
		assertFalse(text.contains("null"), text);
		assertEquals("Open the collection of fig, mangrove, helix first", ForagingWeight.lines(Map.of(), Map.of(), null).getFirst());
	}

	@Test
	void readsContestBests() {
		assertEquals(new ContestBest(TreeType.FIG, 677_516), ContestBest.read("PERSONAL BEST: You increased your Fig Collection by 677,516 during the contest! That's 56,412 more than your previous best!"));
		assertEquals(new ContestBest(TreeType.MANGROVE, 278_877), ContestBest.read("[NPC] Agatha: PERSONAL BEST! You've surpassed your previous record of 278,877 Mangrove logs collected in my Contest!"));
		assertEquals(new ContestBest(TreeType.HELIX, 223_740), ContestBest.read("[NPC] Miria: PERSONAL BEST! You've surpassed your previous record of 223,740 Helix logs collected in my Contest!"));
		// Points also come from hunting and fishing.
		assertNull(ContestBest.read("[NPC] Agatha: You earned a total of 26,411 points! That's a new PERSONAL BEST!"));
		assertNull(ContestBest.read("[MVP+] Someone: PERSONAL BEST: You increased your Fig Collection by 9,677,516 during the contest!"));
	}

	@Test
	void aNewlyReadPartIsNoGain() {
		LevelStats stats = new LevelStats();
		stats.weight(600.0);
		stats.shift(60);
		assertEquals(5, stats.stats(665.0, 1).gained(), 1e-9);
		stats.forgetWeight();
		assertNull(stats.stats(665.0, 1).gained());
	}
}
