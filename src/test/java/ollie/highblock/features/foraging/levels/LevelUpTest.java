package ollie.highblock.features.foraging.levels;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import ollie.highblock.features.foraging.TreeType;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.network.chat.Component;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

class LevelUpTest {
	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static List<String> text(int level, LevelUpMessage.Stats stats) {
		return LevelUpMessage.lines(level, stats).stream().map(Component::getString).toList();
	}

	@Test
	void looksLikeHypixels() {
		List<String> lines = text(73, new LevelUpMessage.Stats(1412, 11_520_000, true, 517.2, 1.3, 11_200_000));
		assertEquals("\u25AC".repeat(64), lines.getFirst());
		assertEquals(List.of("  SKILL LEVEL UP Foraging LXXII\u279CLXXIII", "", "  THIS LEVEL", "   +517.20 (+1.30) Foraging Weight", "   +1,412 trees", "   +3h 12m of chopping",
				"   +11.20M XP to Foraging LXXIV"), lines.subList(1, 8));

		lines = text(60, new LevelUpMessage.Stats(5, 60_000, false, null, null, 900));
		assertEquals(List.of("   +at least 5 trees", "   +at least 1m of chopping"), lines.subList(4, 6));
	}

	@Test
	void countsPerLevelAndAfterARestart() {
		LevelStats stats = new LevelStats();
		stats.onTree();
		stats.time(60_000);
		stats.restart(10.0);
		stats.onTree();
		stats.time(90_000);
		LevelStats later = LevelStats.load(stats.save());
		later.onTree();
		later.time(5_000);
		assertEquals(new LevelUpMessage.Stats(2, 35_000, true, 12.0, 2.0, 7), later.stats(12.0, 7));
		assertEquals(0, LevelStats.load(com.google.gson.JsonParser.parseString("{\"trees\":3}")).stats(null, 1).trees());
	}

	@Test
	void saysWhichWoodIsMissing() {
		assertEquals("mangrove", ForagingWeight.missing(Map.of(TreeType.FIG, 1.0, TreeType.HELIX, 1.0)));
	}
}
