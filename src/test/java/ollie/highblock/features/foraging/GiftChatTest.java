package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import ollie.highblock.core.ChatText;
import ollie.highblock.core.Moment;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The lines are real ones from the game log. */
class GiftChatTest {
	private static final String BAR = "§2§l" + "▬".repeat(64);
	private static final String TITLE = "                                 §r§2§lTREE GIFT";
	private static final String CUT = "                 §r§7You helped cut §r§a100% §r§7of the §r§aFig Tree§r§7.";
	private static final String REWARDS = "§f                       §e+4 rewards gained! §8(hover)";
	private static final String BONUS = "                                §r§d§lBONUS GIFT";
	private static final String STICKS = "                        §r§7§r§aStretching Sticks §r§8x2 §r§8(§r§a10%§r§8)";
	private static final String PHANPYRE = "                     §r§7A §r§dPhanpyre §r§7fell from the Tree!";
	private static final String KARMA = "§d§lKARMA! §r§fYour §r§2Tree Gift §r§fcontained double loot!";

	/** What I would see, in order. */
	private final List<Component> chat = new ArrayList<>();
	private final DropsConfig drops = new DropsConfig();
	private final GiftChat gifts = new GiftChat(chat::add, () -> GiftLook.SENTENCE.format(), (name, amount) -> drops.mentions(name, amount, one -> null));
	private GiftMessages mode = GiftMessages.COMPACT;

	@BeforeAll
	static void startMinecraftRegistries() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private void receive(long ms, String... lines) {
		for (String line : lines) {
			Component message = Component.literal(line);
			if (line.equals(REWARDS)) message = message.copy().withStyle(s -> s.withHoverEvent(new HoverEvent.ShowText(Component.literal("Forest Essence x10"))));
			if (line.equals("SAVED")) {
				gifts.saved(new TreeGift(new Moment(ms, ms * 1_000_000), "Fig", 100.0, 4, List.of(), List.of(), List.of(), List.of()),
						new GiftText.Worth(38_000.0, false, 1768.0, 3, 27_272), new Moment(ms, ms * 1_000_000));
				continue;
			}
			if (gifts.accept(message, mode, new Moment(ms, ms * 1_000_000))) chat.add(message);
		}
	}

	private List<String> shown() {
		return chat.stream().map(ChatText::plain).toList();
	}

	@Test
	void compactIsOneLineWithTheDropsUnderIt() {
		receive(0, KARMA, BAR, TITLE, "", CUT, REWARDS, "", BONUS, STICKS, PHANPYRE, BAR, "hi", "SAVED");
		assertEquals(List.of("KARMA! Your Tree Gift contained double loot!", "hi", "♣ Fig Tree! You cut 100% for 38.0k ★★★",
				"       » Stretching Sticks x2 (10%)", "       » A Phanpyre fell from the Tree!"), shown());
		assertEquals(List.of("Cut 100%", "About 1,768 logs (11.1 enchanted)", "Stars: compared with your last gifts of this wood", "Forest Essence x10"), ChatText.hoverLines(chat.get(2)));
		assertTrue(chat.get(3).getString().contains("§aStretching Sticks"), "lost its colour");
	}

	@Test
	void hiddenStillShowsDropsAndPhantoms() {
		mode = GiftMessages.HIDDEN;
		receive(0, BAR, TITLE, "", CUT, REWARDS, "", BAR, "SAVED");
		assertEquals(List.of(), shown());
		receive(0, BAR, TITLE, "", CUT, REWARDS, "", BONUS, "                §r§6Mango Dye §r§8(§r§a0.0001%§r§8)", PHANPYRE, BAR, "SAVED");
		gifts.giveUpIfLate(new Moment(3000, 3_000_000_000L));
		assertEquals(List.of("       » Mango Dye (0.0001%)", "       » A Phanpyre fell from the Tree!"), shown());
	}

	@Test
	void fullChangesNothing() {
		mode = GiftMessages.FULL;
		receive(0, BAR, TITLE, "", CUT, REWARDS, BAR);
		assertEquals(6, chat.size());
		assertEquals(BAR, chat.getFirst().getString());
	}

	@Test
	void unknownLinesAreShown() {
		receive(0, BAR, TITLE, CUT, REWARDS, "          §r§bSomething new happened!", BAR, "SAVED");
		assertEquals(List.of("♣ Fig Tree! You cut 100% for 38.0k ★★★", "       » Something new happened!"), shown());
	}

	@Test
	void chatInTheMiddleIsShownAndNotTakenForADrop() {
		receive(0, BAR, TITLE, CUT, "[MVP+] Someone: gg", REWARDS, BONUS, "[VIP] Other: lol (100%)", STICKS, BAR, "SAVED");
		assertEquals(List.of("[MVP+] Someone: gg", "[VIP] Other: lol (100%)", "♣ Fig Tree! You cut 100% for 38.0k ★★★",
				"       » Stretching Sticks x2 (10%)"), shown());
	}

	@Test
	void nothingStaysHiddenWithoutTheClosingBar() {
		receive(0, BAR, TITLE, CUT, STICKS);
		gifts.giveUpIfLate(new Moment(900, 900_000_000L));
		assertEquals(0, chat.size());
		gifts.giveUpIfLate(new Moment(1100, 1_100_000_000L));
		assertEquals(4, chat.size());
		receive(1200, "normal");
		assertEquals("normal", shown().getLast());
	}

	@Test
	void otherMessagesWithABarStayWhole() {
		receive(0, BAR, "  §r§6§lSTARLYN CONTEST REWARDS CLAIMED", "  +3 rewards gained!", BAR, "after");
		assertEquals(List.of("▬".repeat(64), "  STARLYN CONTEST REWARDS CLAIMED", "  +3 rewards gained!", "▬".repeat(64), "after"), shown());
	}

	@Test
	void aGiftWeCannotReadIsShownWhole() {
		receive(0, BAR, TITLE, "        You cut something else", REWARDS, BAR);
		assertEquals(4, chat.size());
	}

	@Test
	void aGiftWithoutItsTreeIsShownAnyway() {
		receive(0, BAR, TITLE, CUT, REWARDS, BAR);
		assertEquals(List.of(), shown());
		gifts.giveUpIfLate(new Moment(1100, 1_100_000_000L));
		assertEquals(List.of("♣ Fig Tree! You cut 100% for ? ★★★"), shown());
	}

	@Test
	void hypixelsOwnDyeMessageStays() {
		String announcement = "§d§lWOW! §a[VIP] SomePlayer §efound §6Mango Dye §8#44§e!";
		receive(0, announcement, "[MVP+] Someone: Mango Dye (0.0001%)");
		receive(0, BAR, TITLE, CUT, announcement, REWARDS, BONUS, "[MVP+] Someone: Mango Dye (0.0001%)", BAR, "SAVED");
		assertEquals(5, chat.size(), shown().toString());
		assertTrue(shown().stream().noneMatch(line -> line.contains("MANGO DYE")), "someone else's dye: " + shown());
	}

	@Test
	void onlyTheDropsIWantToReadAbout() {
		String shard = "      §9Hummingbird Shard §8(§a0.25%§8)", karma = "      §fEnchanted Book (Karma I) x2 §8(§a0.2%§8)", dye = "       §6Mango Dye §8(§a0.0001%§8)";
		receive(0, BAR, TITLE, CUT, REWARDS, BONUS, STICKS, shard, "     §7- §9Hummingbird Shard", karma, dye, PHANPYRE, BAR, "SAVED");
		assertEquals(List.of("♣ Fig Tree! You cut 100% for 38.0k ★★★", "       » Stretching Sticks x2 (10%)", "       » Enchanted Book (Karma I) x2 (0.2%)",
				"       » Mango Dye (0.0001%)", "       » A Phanpyre fell from the Tree!"), shown());

		drops.above = DropsConfig.MinValue.K50;
		assertTrue(drops.mentions("Enchanted Book (Karma I)", 2, name -> 30_000.0) && !drops.mentions("Enchanted Book (Karma I)", 1, name -> 30_000.0));
		assertTrue(drops.mentions("Something new", 1, name -> null) && drops.mentions("Mango Dye", 1, name -> 1.0));
		drops.turn("Mango Dye", false);
		drops.turn("Hummingbird Shard", true);
		drops.turn("◆ Fading Blue Rune I", false);
		assertEquals(List.of("Common Foraging Wisdom Booster", "Fading Blue Rune I"), drops.hidden);
		assertEquals("Fading Blue Rune I", drops.choices().stream().filter(name -> !drops.isOn(name)).findFirst().orElseThrow());
	}

	// --- Formats ---

	private static final TreeGift GIFT = new TreeGift(new Moment(0, 0), "Helix", 45.5, 3, List.of(new TreeGift.Reward("Forest Essence", "24", null)),
			List.of(), List.of(), List.of());

	private static List<Component> render(String format) {
		return GiftText.headline(format, GIFT, new GiftText.Worth(142_700.0, true, 6460.0, 2, 9), net.minecraft.network.chat.Style.EMPTY);
	}

	private static String text(String format) {
		return String.join("/", render(format).stream().map(ChatText::plain).toList());
	}

	/** The colour and boldness of each letter, such as "a:ff0000b". */
	private static String letters(String format) {
		StringBuilder all = new StringBuilder();
		render(format).getFirst().visit((style, text) -> {
			for (char letter : text.toCharArray()) all.append(letter).append(String.format(":%06x", style.getColor().getValue())).append(style.isBold() ? "b " : " ");
			return java.util.Optional.empty();
		}, net.minecraft.network.chat.Style.EMPTY);
		return all.toString().strip();
	}

	@Test
	void everyValueCanBeUsed() {
		assertEquals("Helix 45.5% ~142.7k 6,460 3 24 9", text("{tree} {percent} {coins} {logs} {rewards} {essence} {trees}"));
		assertEquals("★★★", text("{stars}"));
		assertEquals("one/two", text("one\\ntwo"));
	}

	@Test
	void tagsCanBeInsideEachOther() {
		assertEquals("a:ff0000 b:800080 c:0000ff", letters("<gradient:#ff0000:#0000ff>abc</gradient>"));
		assertEquals("a:ff0000 b:00ff00b c:0000ff", letters("<gradient:#ff0000:#0000ff>a<bold><color:#00ff00>b</color></bold>c</gradient>"));
		assertEquals("a:ff0000 b:00ff00 c:0000ff", letters("<gradient:#ff0000:#00ff00:#0000ff>abc</gradient>"));
		assertEquals("a:ff0000", letters("<gradient:#ff0000:#0000ff>a</gradient>"));
		assertEquals("a:aaaaaa", letters("<color:gray>a</color>"));
	}

	@Test
	void mistakesAreShownAndNothingIsLost() {
		for (String wrong : List.of("<bold>a", "a</bold>", "<color:nope>a</color>", "<color>a</color>", "<gradient:#ff0000>a</gradient>", "{nope}", "{", "<", "<blink>a</blink>",
				"<bold><color:red>a</bold></color>", "<color:#ff00>a</color>", "")) {
			String shown = text(wrong);
			assertTrue(wrong.isEmpty() ? shown.isEmpty() : !shown.isEmpty(), wrong);
			if (wrong.contains("a")) assertTrue(shown.contains("a"), wrong);
		}
		assertEquals("<bold>a", text("<bold>a"));
		assertEquals("{nope} Helix", text("{nope} {tree}"));
		assertEquals("<color:nope>x</color>", text("<color:nope>x</color>"));
	}

	@Test
	void anEmptyCustomFormatFallsBack() {
		ForagingConfig.ChatPage settings = new ForagingConfig.ChatPage();
		settings.look = GiftLook.CUSTOM;
		settings.custom.format = " ";
		assertEquals(GiftLook.STARS_FIRST.format(), settings.giftFormat());
		settings.custom.format = "{coins}";
		assertEquals("{coins}", settings.giftFormat());
	}

	@Test
	void theLooksSayWhatThePicturesShow() {
		assertEquals(List.of("★★★ You cut 45.5% of a Helix Tree for ~142.7k", "♣ Helix Tree! You cut 45.5% for ~142.7k ★★★", "♣ Cut 45.5% of a Helix Tree +~142.7k ★★★",
				"♣ You helped cut 45.5% of a Helix Tree! +~142.7k ★★★",
				"♣ You felled 45.5% of a Helix Tree!/   ★★★ ~142.7k with 6,460 logs and 24 essence"),
				java.util.Arrays.stream(GiftLook.values()).filter(look -> look.format() != null).map(look -> text(look.format())).toList());
	}

	// --- Sweep details ---

	private final SweepChat sweeps = new SweepChat(chat::add);

	private void sweep(SweepMessages mode, String... lines) {
		for (String line : lines) {
			assertTrue(SweepParser.isSweepMessage(line), line);
			if (sweeps.accept(line, mode, new Moment(0, 0))) chat.add(Component.literal(line));
		}
	}

	@Test
	void sweepDetailsOnOneLine() {
		sweep(SweepMessages.COMPACT, "Sweep Details: 958.71 Sweep", "  Fig Tree Toughness: 3.5 20 Logs",
				"Sweep Details: 947.69 Sweep", "  Fig Tree Toughness: 0 20 Logs", "  Wrong Style: -50% Sweep 9.5 Logs Cut the trunk first!!");
		assertEquals(List.of("Sweep: 958.71 -> 20 logs"), shown());
		sweeps.tick(new Moment(50, 50_000_000));
		sweeps.tick(new Moment(90, 90_000_000));
		assertEquals(List.of("Sweep: 958.71 -> 20 logs", "Sweep: 947.69 -> 9.5 logs (-50%) Cut the trunk first!!"), shown());
		assertEquals(List.of("Fig Tree", "Sweep: 947.69", "Toughness: 0", "Logs: 20", "Wrong Style: -50%, 9.5 logs", "Cut the trunk first!!"),
				ChatText.hoverLines(chat.get(1)));
	}

	@Test
	void sweepDetailsFullAndHidden() {
		String[] lines = {"Sweep Details: 958.71 Sweep", "  Fig Tree Toughness: 3.5 20 Logs", "  Axe throw: -50% Sweep 10 Logs"};
		sweep(SweepMessages.HIDDEN, lines);
		sweeps.tick(new Moment(90, 90_000_000));
		assertEquals(0, chat.size());
		sweep(SweepMessages.FULL, lines);
		sweeps.tick(new Moment(90, 90_000_000));
		assertEquals(3, chat.size());
	}
}
