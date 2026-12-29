package ollie.highblock;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import io.github.notenoughupdates.moulconfig.annotations.Accordion;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import ollie.highblock.core.SettingsJson;
import ollie.highblock.core.menu.Menu;
import ollie.highblock.core.menu.MenuLine;
import ollie.highblock.core.menu.MenuPage;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** What is on which page of the settings screen. */
class SettingsPagesTest {
	/** Every other switch must be a feature, or "Turn off all features" would leave it on. */
	private static final Set<String> CHOICES = Set.of("colourBySize", "mangroves", "hiveLine", "grouped", "pace", "buff", "beaconBoost", "axe", "onlyChopping", "level", "rank",
			"weight", "milestones", "contestTimer", "dailyTrees", "wasted", "auctionPrices", "fillIn", "ownOutline", "ownSize", "bold");

	private final ModConfig config = new ModConfig();
	private final Menu menu = SettingsMenu.create(config, new Setup(config, Path.of("nowhere"), () -> { }, line -> { }), "1");

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void everySettingIsOnOnePage() {
		Map<Object, Set<Field>> found = new java.util.IdentityHashMap<>();
		for (MenuPage page : menu.pages()) {
			if (page.getIdentifier().equals("foraging")) continue;
			for (MenuLine line : page.lines()) {
				if (line.getField() != null) assertTrue(found.computeIfAbsent(line.owner(), owner -> new HashSet<>()).add(line.getField()), line.getPath() + " is there twice");
			}
		}
		for (Object owner : SettingsJson.paths(config).keySet()) {
			for (Field field : owner.getClass().getFields()) {
				if (!field.isAnnotationPresent(ConfigOption.class) || field.isAnnotationPresent(Accordion.class)) continue;
				boolean onHome = menu.page("foraging").lines().stream().anyMatch(line -> field.equals(line.getField()) && (!line.isSwitch() || line.getAccordionId() >= 0)); // No copies.
				assertTrue(onHome || found.getOrDefault(owner, Set.of()).contains(field), field + " is on no page");
			}
		}
	}

	@Test
	void pagesAreShortAndCanBeReadAtOnce() {
		for (MenuPage page : menu.pages()) {
			assertTrue(page.top().size() <= 13, page.name() + " has " + page.top().size() + " lines");
			for (MenuLine line : page.lines()) assertFalse(line.name().isBlank() || line.name().length() > 32, line.getPath() + " is called " + line.name());
		}
	}

	@Test
	void everySwitchIsAFeatureOrAChoice() {
		for (MenuLine line : menu.lines().filter(one -> one.isSwitch() && one.getField() != null && (!one.getCategory().getIdentifier().equals("foraging") || one.getAccordionId() >= 0)).toList()) {
			assertNotEquals(line.isFeature(), CHOICES.contains(line.getField().getName()), line.getPath());
		}
	}

	/** Links in chat, on panels and on the first page. */
	@Test
	void everyLinkLeadsSomewhere() throws Exception {
		Pattern link = Pattern.compile("(?:ModChat\\.settings|openScreen|leadsTo|say)\\((?:\"[^\"]*\", )?\"([a-z]+(?:/[^\"]+)?)\"");
		int links = 0;
		try (Stream<Path> all = Files.walk(Path.of("src/main/java"))) {
			for (Path file : all.filter(one -> one.toString().endsWith(".java")).toList()) {
				for (var match : link.matcher(Files.readString(file)).results().toList()) {
					String place = match.group(1);
					assertTrue(menu.page(place) != null || menu.find(place) != null, file + " leads to " + place);
					links++;
				}
			}
		}
		assertTrue(links > 14, "only found " + links);
	}

	@Test
	void theFirstPageHasTheSameSettings() {
		for (MenuLine line : menu.page("foraging").top()) {
			if (line.getField() == null || !line.isSwitch()) continue;
			assertTrue(line.description().length() <= 58, "does not fit: " + line.description());
			boolean before = (boolean) line.get();
			line.set(!before);
			assertTrue(menu.lines().anyMatch(other -> other != line && other.owner() == line.owner() && line.getField().equals(other.getField()) && other.get().equals(!before)), line.getPath());
			line.set(before);
		}
	}

	@Test
	void oneSwitchForSeveralRemembersThem() {
		config.foraging.helpers.lushlilac = false;
		for (String place : List.of("looks/bigFig", "looks/color", "trees/show", "chat/look", "chat/hiveSound", "chat/Sounds", "about/Undo", "about/Other mods", "data/Keys", "general/hiveKey", "data/fillIn", "home/start", "home/editLayout", "panels/boldText", "chat/Drops to mention")) assertNotNull(menu.find(place), place);
		MenuLine plants = menu.find("home/Plants");
		assertEquals(true, plants.get());
		plants.set(false);
		assertFalse(config.foraging.helpers.veilshrooms || config.foraging.helpers.seaLumies);
		assertEquals(false, plants.get());
		plants.set(true);
		assertTrue(config.foraging.helpers.veilshrooms && config.foraging.helpers.seaLumies);
		assertFalse(config.foraging.helpers.lushlilac);
	}

	@Test
	void theSearchKnowsOtherWords() {
		Map<String, String> places = Map.of("glow", "looks/All outlines", "outline", "trees/highlight", "bee", "islands/queenBee", "hive", "general/hiveKey", "beep", "chat/Sounds",
				"purple", "looks/set", "timer", "trees/tags", "dye", "trees/dyeGlow", "skyhanni", "foraging/start");
		places.forEach((word, place) -> assertTrue(menu.find(place).isFoundBy(word), word));
		assertFalse(menu.find("foraging/tags").isFoundBy("timer"), "found twice");
	}

	/** For the report. */
	@Test
	void countLines() {
		Map<String, Integer> lines = new HashMap<>();
		for (MenuPage page : menu.pages()) lines.put(page.name(), page.top().size());
		System.out.println("LINES " + lines);
		assertEquals(List.of("home", "foraging", "trees", "islands", "panels", "levels", "chat", "looks", "general"), menu.pages().stream().map(MenuPage::getIdentifier).toList());
	}
}
