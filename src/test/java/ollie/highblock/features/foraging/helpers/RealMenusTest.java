package ollie.highblock.features.foraging.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;

import ollie.highblock.core.Island;
import ollie.highblock.core.panel.PanelStyle;
import ollie.highblock.features.foraging.Fortune;
import ollie.highblock.features.foraging.PanelLine;
import ollie.highblock.features.foraging.TreeType;
import ollie.highblock.testing.RealMenus;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** What Hypixel really shows, and what we make of it. */
class RealMenusTest {
	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void contestPanel() {
		assertEquals(List.of(new PanelLine("Contest 8m37s", "1.2k RARE", PanelStyle.RARE.first()), new PanelLine("To Epic", "+844", PanelStyle.EPIC.first())),
				Contest.read(RealMenus.screen(0).sidebar()).lines());
		// It says +772 over Divine, which starts at 8,000. The next one is at 12,000.
		Contest late = Contest.read(RealMenus.screen(1).sidebar());
		assertEquals(new Contest("0m48s", "8.8k", "DIVINE", "Special", "3,228"), late);
		assertEquals("~1,500", Contest.read(List.of("Miria's Contest 1m2s", "DIVINE with 18.5k", "+3.5k over Divine")).missing());
		assertNull(Contest.read(List.of("Miria's Contest 1m2s", "SPECIAL with 28.5k", "+8.5k over Special")).next());
	}

	@Test
	void tabList() {
		List<String> tab = RealMenus.screen(1).tab_list();
		assertEquals(Island.MOONGLADE_MARSH, Island.fromTabList(tab));
		BeaconBoost boost = new BeaconBoost();
		boost.onTabList(tab);
		assertNull(boost.line(0), "no stacks");
		assertNull(Fortune.of(tab, TreeType.FIG), "my Fig Fortune isn't in it");
		// The temple's 21.82 looks the same as my own line.
		assertEquals(1_795, Fortune.of(List.of("Foraging Fortune: 1695", "Fig Fortune: 100", "Foraging Fortune: 21.82"), TreeType.FIG));
	}

	@Test
	void heartOfTheForest() {
		List<String> upgrades = MenuHints.upgrades(RealMenus.items("Heart of the Forest", 1));
		assertEquals(List.of("Forest Whispers: 30,969,283", "Desert Whispers: 304,492", "Two-for-one: 14 Desert (you can)"), upgrades.subList(0, 3));
		assertEquals("Half Full: 382,898 Desert (78,406 short)", upgrades.getLast());
		Map<String, HeartIcons.Level> expected = Map.of("Forest Speed", new HeartIcons.Level(35, false), "Half Full", new HeartIcons.Level(21, false));
		expected.forEach((name, level) -> assertEquals(level, HeartIcons.read(perk(1, name))));
		assertEquals(new HeartIcons.Level(50, true), HeartIcons.read(perk(0, "Foraging Fortune")));
		assertNull(HeartIcons.read(perk(0, "Collector")), "it says level 1, but I don't have it");
	}

	private static List<String> perk(int page, String name) {
		return RealMenus.items("Heart of the Forest", page).stream().filter(item -> item.name().equals(name)).findFirst().orElseThrow().lore();
	}

	@Test
	void shops() {
		Map<String, Double> prices = Map.of("Shard Crow", 30_000.0, "Enchantment Forest Pledge 3", 60_000.0, "Moonglade Ring", 90_000.0, "Moonglade Talisman", 45_000.0, "Moonglade Jewel", 50_000.0);
		List<String> lines = MenuHints.perCoupon(RealMenus.items("Agatha's Shop"), prices::get);
		assertEquals(List.of("Coins per coupon", "Crow Shard: 2,000", "Forest Pledge III: 2,000", "Moonglade Talisman: 1,500", "Moonglade Ring: 1,500", "Moonglade Jewel: 1,000"), lines.subList(0, 6));
		assertEquals(0, lines.stream().filter(line -> line.contains("Fig Fortune") || line.contains("[Lvl") || line.contains("Shiniest")).count(), "none of these can be sold");
		assertEquals("Petalfall I: 5", MenuHints.perCoupon(RealMenus.items("Miria's Shop"), Map.of("Enchantment Petalfall 1", 100.0)::get).get(1));
	}

	@Test
	void beaconButtons() {
		assertEquals("Lime", BeaconTuner.find(BeaconTuner.COLOR, RealMenus.item("Tune Frequency", "Color").lore()));
		assertEquals("5", BeaconTuner.find(BeaconTuner.SPEED, RealMenus.item("Tune Frequency", "Speed").lore()));
		assertEquals("Low", BeaconTuner.find(BeaconTuner.PITCH, RealMenus.item("Tune Frequency", "Pitch").lore()));
	}
}
