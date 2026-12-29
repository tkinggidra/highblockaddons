package ollie.highblock.features.foraging.insights;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ollie.highblock.core.MenuItem;
import ollie.highblock.testing.RealMenus;
import ollie.highblock.features.foraging.ForagingConfig;
import ollie.highblock.features.foraging.PanelLine;
import ollie.highblock.features.foraging.TreeType;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

class InsightsTest {
	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static JsonObject json(String text) {
		return JsonParser.parseString(text).getAsJsonObject();
	}

	private static JsonObject chop(String type, long chopMs, long wayMs) {
		return json(String.format("""
				{"tree_type":"%s","chop_ms":%d,"hands_on_ms":%d,"last_hit_to_gift_ms":500,"travel_ms":%d,"sweeps":[{"penalties":[]},{"penalties":[{"name":"Wrong Style"}]}]}""", type, chopMs, chopMs - 500, wayMs));
	}

	@Test
	void bestWoodFirst() {
		List<WoodRates.Rate> rates = WoodRates.of(List.of(chop("mangrove", 6_000, 3_000), chop("fig", 3_000, 1_000), chop("fig", 3_000, 0)), line -> 10_000.0);
		assertEquals(List.of(new WoodRates.Rate(TreeType.FIG, 1, 9_000_000), new WoodRates.Rate(TreeType.MANGROVE, 1, 4_000_000)), rates);
		assertEquals("Fig: 9.0M/h (1 trees, too few to be sure)", WoodRates.lines(rates).getFirst());
	}

	@Test
	void whereTheTimeGoes() {
		assertEquals(List.of("Fig, last 2: 2.5s chopping, 0.5s waiting, 1.0s to the next", "  2 of 4 sweeps cut half as much (wrong part first)", "  hit again after it was done: 1 of 2 trees"),
				TimeLost.lines(List.of(chop("fig", 3_000, 1_000), chop("fig", 3_000, 1_000)), List.of(json("{\"tree_type\":\"fig\",\"ending\":\"helped\"}"), json("{\"tree_type\":\"fig\",\"ending\":\"right\"}"))));
	}

	/** From screenshots of 28 December. */
	@Test
	void giftsFromSwoop(@TempDir Path folder) {
		Path file = folder.resolve("swoop.json");
		Swoop swoop = new Swoop(file, () -> "Papaya");
		assertEquals("Helix: open its milestones at Swoop once", Milestones.lines(swoop::gifts).getLast());
		swoop.onTree(chop("helix", 1, 1)); // Our own count alone would be wrong.
		assertNull(swoop.gifts(TreeType.HELIX));
		swoop.look("Helix Tree Milestones", List.of(milestone("VI", "1,000", "1,932/1k"), milestone("VII", "2,500", "                    1,932/2.5k")));
		swoop.onTree(chop("helix", 1, 1));
		assertEquals("Helix: 1,933 of 2,500 gifts, 567 to go", Milestones.lines(swoop::gifts).getLast());
		assertEquals(List.of(), Milestones.near(swoop::gifts));
		swoop.look("Fig Tree Milestones", List.of(milestone("VII", "2,500", "24,243/2.5k")));
		Swoop later = new Swoop(file, () -> "Papaya");
		assertEquals("Fig: all done, 24,243 gifts", Milestones.lines(later::gifts).getFirst());
		assertNull(new Swoop(file, () -> "Mango").gifts(TreeType.FIG));
	}

	private static MenuItem milestone(String number, String needs, String progress) {
		return new MenuItem("Helix Tree Milestone " + number, List.of("Collect " + needs + " Tree Gifts from Helix", "Trees to unlock this milestone!", "", "Progress to Milestone VII: 77.3%", progress, "", "+150,000 Foraging Experience"));
	}

	@Test
	void nearMilestone() {
		assertEquals(List.of(new PanelLine("Helix milestone", "2,300 / 2,500")), Milestones.near(type -> type == TreeType.HELIX ? new Swoop.Gifts(2_300, List.of(10, 2_500)) : null));
	}

	@Test
	void whichPartFirst(@TempDir Path folder) {
		Swoop swoop = new Swoop(folder.resolve("swoop.json"), () -> null);
		assertNull(swoop.style(TreeType.FIG));
		swoop.look("Swoop", RealMenus.items("Swoop"));
		assertEquals("Trunk \u2192 Branches", swoop.style(TreeType.FIG));
		assertEquals("Branches \u2192 Trunk \u2192 Roots", swoop.style(TreeType.MANGROVE), "it goes on on the next line");
		assertEquals("Beige Logs \u2192 Red Logs", swoop.style(TreeType.HELIX));
	}

	@Test
	void realMilestones(@TempDir Path folder) {
		Swoop swoop = new Swoop(folder.resolve("swoop.json"), () -> "Papaya");
		for (String wood : List.of("Fig", "Mangrove", "Helix")) swoop.look(wood + " Tree Milestones", RealMenus.items(wood + " Tree Milestones"));
		List<Integer> steps = List.of(10, 25, 100, 250, 500, 1_000, 2_500);
		assertEquals(List.of(new Swoop.Gifts(25_590, steps), new Swoop.Gifts(1_890, steps), new Swoop.Gifts(2_118, steps)), List.of(swoop.gifts(TreeType.FIG), swoop.gifts(TreeType.MANGROVE), swoop.gifts(TreeType.HELIX)));
	}
}
