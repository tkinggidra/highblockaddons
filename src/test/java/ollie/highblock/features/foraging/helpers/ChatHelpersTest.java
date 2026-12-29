package ollie.highblock.features.foraging.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import ollie.highblock.features.foraging.GameItem;
import ollie.highblock.core.MenuItem;
import ollie.highblock.core.panel.PanelStyle;
import ollie.highblock.features.foraging.PanelLine;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;

class ChatHelpersTest {
	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void buffOfTheDay() {
		DailyBuff buff = new DailyBuff();
		buff.onMessage("New buff: Gain +10 Sweep."); // Without the line before we don't know whose it is.
		assertEquals(List.of(), buff.lines());
		buff.onMessage("New day! Your Lottery buff changed!");
		assertTrue(buff.onMessage("New buff: Gain +50 Fig Fortune."));
		assertEquals(List.of("Lottery: +50 Fig Fortune"), buff.lines());
		buff.onMessage("New day! Your Beekeeper buff changed!");
		buff.onMessage("New buff: Honeyhives refill 20% faster.");
		assertEquals(List.of("Beekeeper: Honeyhives refill 20% faster", "Lottery: +50 Fig Fortune"), buff.lines());
	}

	@Test
	void axeTimeIsLearned() {
		AxeTimers axe = new AxeTimers();
		assertNull(axe.text(0));
		axe.onMessage("You used your Axe Toss Axe Ability!", 1_000);
		assertEquals("Axe Toss: 118s", axe.text(1_000));
		axe.onMessage("Throwing Axe is now available!", 5_000);
		assertEquals("Axe Toss: soon", axe.text(200_000));
		axe.onMessage("Axe Toss is now available!", 91_000);
		assertEquals("Axe Toss: ready", axe.text(92_000));
		axe.onMessage("You used your Axe Toss Axe Ability!", 100_000);
		assertEquals("Axe Toss: 90s", axe.text(100_000));
	}

	@Test
	void contestOnOneLine() {
		List<String> chat = new ArrayList<>();
		SisterChat sisters = new SisterChat(line -> chat.add(line.getString()));
		assertTrue(sisters.accept(Component.literal("[NPC] Agatha: You reached the DIVINE Bracket in my contest!"), 0));
		assertTrue(sisters.accept(Component.literal("[NPC] Agatha: You earned a total of 10,556 points! That's a new PERSONAL BEST!"), 10));
		assertTrue(sisters.accept(Component.literal("[NPC] Agatha: Come see me at  Moonglade Marsh or CLICK HERE to claim your rewards!"), 20));
		sisters.tick(100);
		assertTrue(chat.isEmpty());
		sisters.tick(700);
		assertEquals(List.of("[Agatha] 10,556 points, DIVINE, 1,444 short of SPECIAL, personal best!"), chat);

		List<String> other = new ArrayList<>();
		SisterChat without = new SisterChat(line -> other.add(line.getString()));
		without.accept(Component.literal("[NPC] Agatha: You reached the RARE Bracket in my contest!"), 0);
		without.tick(700);
		assertEquals(List.of("[NPC] Agatha: You reached the RARE Bracket in my contest!"), other);
		assertFalse(without.accept(Component.literal("[NPC] Agatha: Hello there!"), 800));
	}

	@Test
	void contestTimesAndSidebar() {
		long end = java.time.Instant.parse("2026-12-28T14:34:34Z").toEpochMilli(); // From my log.
		assertEquals("4:12", Contests.countdown(end - 252_000));
		assertNull(Contests.countdown(end - 301_000));
		assertNull(Contests.countdown(end + 1_000));
		assertEquals("500 short of EPIC", Contests.next("Miria", 2_000));
		assertNull(Contests.next("Agatha", 12_000));

		// From a screenshot of 28 December.
		Contest contest = Contest.read(List.of("12/28/26 m185AJ", "Autumn 9th", "Purse: 535,809,546", "", "Agatha's Contest 17m10s", " COMMON with 194", " Uncommon requires +56", "", "www.hypixel.net"));
		assertEquals(new Contest("17m10s", "194", "COMMON", "Uncommon", "56"), contest);
		assertEquals(List.of(new PanelLine("Contest 17m10s", "194 COMMON"), new PanelLine("To Uncommon", "+56", PanelStyle.UNCOMMON.first())), contest.lines());
		assertEquals(List.of(), Contest.read(List.of("Miria's Contest 45s")).lines());
		assertNull(Contest.read(List.of("Autumn 9th", " COMMON with 194")));
	}

	@Test
	void styleTips() {
		StyleTip tip = new StyleTip();
		tip.onMessage("Wrong Style: -50% Sweep 6.5 Logs Cut the beige logs first!!", 0);
		assertEquals("Cut the beige logs first", tip.text(1_000));
		tip.onMessage("Wrong Style: -50% Sweep 6.5 Logs Cut the beige logs first!!", 3_000);
		assertNull(tip.text(3_100));
		tip.onNewTree();
		tip.onMessage("Wrong Style: -50% Sweep 10 Logs Cut the trunk first!!", 5_000);
		assertEquals("Cut the trunk first", tip.text(5_100));

		tip = new StyleTip();
		tip.onAim("Trunk \u2192 Branches", 0);
		assertEquals("Trunk \u2192 Branches", tip.text(1_000));
		assertNull(tip.text(2_000));
	}

	@Test
	void beacon() {
		BeaconBoost boost = new BeaconBoost();
		boost.onMessage("Moonglade Beacon grants everyone on the island +15 Fig Fortune and +15 Mangrove Fortune!", 0);
		assertEquals(new PanelLine("Moonglade Beacon", "+15  ~20m", PanelStyle.FORTUNE), boost.line(1));
		assertEquals("+15  ~1m", boost.line(19 * 60_000 + 30_000).right());
		assertNull(boost.line(20 * 60_000));

		// From a screenshot of 28 December.
		boost = new BeaconBoost();
		boost.onTabList(List.of("Skills:", " Foraging 57: MAX", "Moonglade Beacon: 1 Stack", " +7.2\u2618 Fig Fortune", " +7.2\u2618 Mangrove Fortune", " Cooldown: AVAILABLE", " Foraging Fortune: \u26181690"));
		assertEquals(new PanelLine("Moonglade Beacon x1", "+7.2", PanelStyle.FORTUNE), boost.line(0));
		boost.onMessage("Moonglade Beacon grants everyone on the island +15 Fig Fortune and +15 Mangrove Fortune!", 0);
		assertEquals("+7.2  ~20m", boost.line(1).right());
		boost.onTabList(List.of("Moonglade Beacon: None"));
		assertNull(boost.line(1));
	}

	@Test
	void timberAndDrops() {
		assertEquals("X TIMBER! X", Alert.timber().getString());
		assertEquals("Chameleon Shard, Vinesap!", Alert.drops(List.of(Component.literal("Chameleon Shard"), Component.literal("Vinesap"))).getString());
		assertEquals(0xFFAA00, GameItem.fromName("Chameleon Shard").rarity().color());
	}

	@Test
	void regeneratingTree() {
		HelpersConfig config = new HelpersConfig();
		String line = "You cannot damage a tree while it is regenerating!";
		assertFalse(new ChatNoise().hides(line, config, true, 0));
		config.hideRegrowing = true;
		assertTrue(new ChatNoise().hides(line, config, true, 0));
		String[] left = {"12s"};
		TreeProgress progress = new TreeProgress(config, () -> left[0]);
		assertNull(progress.regrowing());
		progress.onRegrowing();
		assertEquals("Growing back: 12s", progress.regrowing());
		left[0] = null;
		assertEquals("Growing back", progress.regrowing());
	}

	@Test
	void onlyMobsIWant() {
		List<String> gift = List.of("TREE GIFT", "      A Dreadwing fell from the Tree!");
		assertEquals("Dreadwing", RareAlerts.mob(gift, MobAlert.DREADWING).orElseThrow());
		assertTrue(RareAlerts.mob(List.of("A Phanpyre fell from the Tree!"), MobAlert.DREADWING).isEmpty());
		assertTrue(RareAlerts.mob(List.of("A Phanpyre fell from the Tree!"), MobAlert.ALL).isPresent());
		assertTrue(RareAlerts.mob(gift, MobAlert.OFF).isEmpty());
	}

	@Test
	void hidesOnlyTheNoise() {
		HelpersConfig config = new HelpersConfig();
		ChatNoise noise = new ChatNoise();
		assertFalse(noise.hides("The toughness of this tree is way too high!", config, true, 0));
		assertTrue(noise.hides("The toughness of this tree is way too high!", config, true, 5_000));
		assertFalse(noise.hides("New buff: Gain +50 Speed.", config, false, 0)); // Could be anything.
		assertTrue(noise.hides("New day! Your Lottery buff changed!", config, false, 0));
		assertTrue(noise.hides("New buff: Gain +50 Fig Fortune.", config, false, 0));
		assertFalse(noise.hides("New day! Your Lottery buff changed!", config, true, 0));
	}

	@Test
	void coinsPerCoupon() {
		assertEquals(List.of("Coins per coupon", "Booster: 500", "Vinesap x64: 64", "Hat: no price"), MenuHints.perCoupon(List.of(
				new MenuItem("Hat", List.of("Cost", "Agatha's Coupon x5")),
				new MenuItem("Vinesap x64", List.of("Cost", "Agatha's Coupon x10")),
				new MenuItem("Booster", List.of("Cost", "Agatha's Coupon x40"))), Map.of("Vinesap", 10.0, "Booster", 20_000.0)::get));
	}
}
