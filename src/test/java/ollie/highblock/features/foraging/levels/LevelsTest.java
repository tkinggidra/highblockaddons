package ollie.highblock.features.foraging.levels;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import ollie.highblock.features.foraging.TreeType;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

class LevelsTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void followsHypixelsTable() {
		assertEquals(55_172_425, ForagingLevels.total(50));
		assertEquals(91_572_425, ForagingLevels.total(57));
		assertEquals(6_100_000, ForagingLevels.step(57));
		assertEquals(7_000_000, ForagingLevels.step(60));
		assertEquals(7_300_000, ForagingLevels.step(61));

		assertEquals(new ForagingLevels.Level(57, 0, 6_400_000), ForagingLevels.of(91_572_425));
		assertEquals(56, ForagingLevels.of(91_572_424).level());
		assertEquals(new ForagingLevels.Level(0, 10, 50), ForagingLevels.of(10));
	}

	@Test
	void growsFasterEveryTenLevels() {
		Map<Integer, List<Long>> stepAndTotal = Map.of(70, List.of(10_000_000L, 198_172_425L), 71, List.of(10_400_000L, 208_572_425L),
				74, List.of(11_600_000L, 242_172_425L), 80, List.of(14_000_000L, 320_172_425L), 81, List.of(14_500_000L, 334_672_425L),
				90, List.of(19_000_000L, 487_672_425L), 100, List.of(25_000_000L, 710_672_425L));
		stepAndTotal.forEach((level, xp) -> assertEquals(xp, List.of(ForagingLevels.step(level), ForagingLevels.total(level)), "level " + level));
		assertEquals(12_000_000, ForagingLevels.step(75));
		assertEquals(25_700_000, ForagingLevels.step(101));
		assertEquals(new ForagingLevels.Level(74, 0, 12_000_000), ForagingLevels.of(242_172_425));
	}

	/** Level 74 began 1M XP earlier in older versions. Who had it there may not get its message again. */
	@Test
	void knowsTheLevelOlderVersionsShowed() {
		assertEquals(74, ForagingLevels.shownBefore(241_172_425));
		assertEquals(73, ForagingLevels.shownBefore(241_172_424));
		assertEquals(73, ForagingLevels.of(241_172_425).level());
	}

	@Test
	void readsTheHotbar() {
		XpCounter xp = new XpCounter(null);
		assertTrue(xp.onBar("1,200/1,200❤     +54.6 Foraging (136,717,213/0)     300/300✎"));
		assertEquals(228_289_638L, xp.total());
		assertFalse(xp.onBar("+54.6 Mining (136,717,213/0)"));
		XpCounter lower = new XpCounter(null);
		assertTrue(lower.onBar("+5 Foraging (1,000/4M)"));
		assertEquals(ForagingLevels.total(49) + 1000, lower.total());
	}

	@Test
	void giftsCountUntilTheGameSaysIt() {
		XpCounter xp = new XpCounter(1_000_000L);
		xp.onBar("+10 Foraging (100/0)");
		long start = xp.total();
		xp.onGift(2_000);
		assertEquals(start + 2_000, xp.total());
		// The game counted more than the gift said. The gift may not count twice.
		xp.onBar("+10 Foraging (2,600/0)");
		assertEquals(start + 2_500, xp.total());
		assertEquals(10 + 2_500, xp.gained());
		assertEquals(0, xp.perTree(), "too few trees to say");
		xp.onGift(2_000);
		xp.onGift(2_000);
		// Most XP comes from the logs, so it isn't what the gifts say.
		xp.onBar("+10 Foraging (30,100/0)");
		assertEquals(10_003, xp.perTree(), 1);
	}

	@Test
	void readsCollections() {
		assertEquals(new CollectionReader.Collected(TreeType.FIG, 1_234_567, true, true),
				CollectionReader.read("Fig Log IX", List.of("Total Collected: 1,234,567"), "Me"));
		assertEquals(new CollectionReader.Collected(TreeType.DARK_OAK, 1_000, true, true),
				CollectionReader.read("Dark Oak Log", List.of("Total collected: 9,000", "Co-op Contributions:", "[MVP+] Friend: 8,000", "[VIP] Me: 1,000"), "Me"));
		assertFalse(CollectionReader.read("Fig Log", List.of("Total collected: 9,000", "Co-op Contributions:", "Friend: 8,000"), "Me").mine());
		assertNull(CollectionReader.read("Wheat IX", List.of("Total Collected: 5"), "Me"));
		assertNull(CollectionReader.read("Fig Log", List.of("Click to view!"), "Me"));
	}
}
