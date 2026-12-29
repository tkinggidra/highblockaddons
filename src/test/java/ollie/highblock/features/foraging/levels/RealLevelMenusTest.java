package ollie.highblock.features.foraging.levels;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ollie.highblock.features.foraging.TreeType;
import ollie.highblock.testing.RealMenus;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** What the menus really say, and what we make of it. */
class RealLevelMenusTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void myOwnLogsWithoutThoseOfMyCoop() {
		assertEquals(new CollectionReader.Collected(TreeType.FIG, 55_204_168, true, true), read("Fig Log Collection", "Fig Log IX"));
		assertEquals(new CollectionReader.Collected(TreeType.MANGROVE, 4_095_625, true, true), read("Mangrove Log Collection", "Mangrove Log IX"));
		assertEquals(new CollectionReader.Collected(TreeType.HELIX, 4_324_684, true, true), read("Helix Log Collection", "Helix Log IX"));
		// The list of all of them only has rounded numbers.
		assertEquals(new CollectionReader.Collected(TreeType.FIG, 55_200_000, true, false), read("Foraging Collections", "Fig Log IX"));
		assertEquals(new CollectionReader.Collected(TreeType.ACACIA, 767, true, true), read("Foraging Collections", "Acacia Log IX"));
	}

	private static CollectionReader.Collected read(String menu, String item) {
		return CollectionReader.read(item, RealMenus.item(menu, item).lore(), "Me");
	}

	@Test
	void someoneWhoLeftIsStillInTheTotal() {
		assertEquals(1_300_000, CollectionReader.read("Fig Log", List.of("Total Collected: 9,000,000", "Co-op Contributions:", "Me: 1.2M", "Friend: 5k"), "Me").logs());
	}

	/** Opens every menu once, starting with what rc4 had saved: the logs of my whole co-op, and no contest bests. */
	@Test
	void readsMyWholeWeight(@TempDir Path folder) throws Exception {
		Path file = folder.resolve("levels.json");
		Files.writeString(file, "{\"Papaya\":{\"xp\":242000000,\"reached_level\":74,\"fig\":55394168,\"mangrove\":4142025,\"helix\":4329284,\"coop\":true,\"weight_version\":2,\"weight\":646.78}}");
		Levels levels = new Levels(new LevelsConfig(), file, () -> "Papaya", null, type -> type == TreeType.FIG, () -> 60_000L);
		levels.open(null, "Papaya");
		levels.weigh();
		assertTrue(levels.lines().toString().contains("(co-op)"), "not mine alone yet");
		for (String title : List.of("Foraging Collections", "Fig Log Collection", "Mangrove Log Collection", "Helix Log Collection", "Agatha", "Miria", "Your Skills")) {
			levels.look(title, RealMenus.items(title), "Me");
			levels.look(title, RealMenus.items(title), "Me");
		}
		levels.weigh();
		levels.save();
		JsonObject mine = JsonParser.parseString(Files.readString(file)).getAsJsonObject().getAsJsonObject("Papaya");
		assertEquals(677_516, mine.get("contest_best_fig").getAsLong());
		assertEquals(294_148, mine.get("contest_best_mangrove").getAsLong());
		assertEquals(257_934, mine.get("contest_best_helix").getAsLong());
		assertEquals(242_758_681, mine.get("xp").getAsLong());
		assertFalse(mine.has("coop"));
		assertEquals(55_204_168 / 100_000.0 + 4_095_625 / 55_000.0 + 4_324_684 / 42_000.0 + 677_516 / 10_000.0 + 294_148 / 5_000.0 + 257_934 / 4_500.0 + 10, mine.get("weight").getAsDouble(), 0.001);
		// None of that was chopped on this level.
		assertEquals(mine.get("weight").getAsDouble(), mine.getAsJsonObject("this_level").get("start_weight").getAsDouble(), 0.001);
		assertFalse(levels.lines().toString().contains("co-op"));
	}

	@Test
	void anOlderMenuTakesNoXpBack() {
		XpCounter xp = new XpCounter(100L);
		assertTrue(xp.onMenu(150));
		assertFalse(xp.onMenu(140));
		assertEquals(150, xp.total());
		assertEquals(0, xp.gained());
	}
}
