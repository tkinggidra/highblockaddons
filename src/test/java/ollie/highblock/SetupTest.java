package ollie.highblock;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonObject;

import ollie.highblock.core.ConfigFile;
import ollie.highblock.core.SettingsJson;
import ollie.highblock.core.menu.MenuLine;
import ollie.highblock.core.panel.PanelPosition;
import ollie.highblock.features.foraging.ColorSet;
import ollie.highblock.features.foraging.GiftMessages;
import ollie.highblock.features.foraging.SweepMessages;
import ollie.highblock.features.foraging.helpers.MobAlert;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Turning everything off, the recommended setup, and back. */
class SetupTest {
	@TempDir
	Path dir;
	private final List<Component> chat = new ArrayList<>();

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private Setup setup(ModConfig config) {
		return new Setup(config, dir.resolve("undo.json"), () -> { }, chat::add);
	}

	/** Settings with something of its own almost everywhere. */
	private static ModConfig mine() {
		ModConfig config = Defaults.fresh();
		var foraging = config.foraging;
		foraging.colors.set = ColorSet.NEON;
		foraging.colors.tick();
		foraging.colors.helix.fill = "0:1:2:3:4";
		foraging.helpers.lushlilac = false;
		foraging.helpers.mobAlert = MobAlert.ALL;
		foraging.chat.gifts = GiftMessages.HIDDEN;
		foraging.chat.custom.format = "{coins} \"é\\n";
		foraging.done.sound.volume = 15;
		foraging.done.advanced.record = true;
		foraging.colors.looks.fig = "my picture";
		foraging.trees.tag.size = 70;
		config.highlights.width = 4.5f;
		config.repair();
		return config;
	}

	@Test
	void offIsReallyOffAndUndoGivesEverythingBack() {
		ModConfig config = mine();
		JsonObject before = SettingsJson.read(config);
		setup(config).turnAllOff();
		for (MenuLine feature : SettingsMenu.create(config, setup(config), "").features()) assertTrue(feature.isOff(), feature.getPath());
		assertEquals(List.of(GiftMessages.FULL, SweepMessages.FULL, MobAlert.OFF), List.of(config.foraging.chat.gifts, config.foraging.chat.sweep, config.foraging.helpers.mobAlert));
		assertEquals("0:1:2:3:4", config.foraging.colors.helix.fill);
		assertEquals(15, config.foraging.done.sound.volume);
		assertTrue(config.newFeaturesOff);

		setup(config).undo(); // A new one, as after a restart.
		config.foraging.colors.tick();
		assertEquals(before, SettingsJson.read(config));
	}

	@Test
	void undoGoesBackOneStepAtATime() {
		ModConfig config = mine();
		JsonObject before = SettingsJson.read(config);
		Setup setup = setup(config);
		setup.turnAllOff();
		JsonObject off = SettingsJson.read(config);
		setup.useRecommended();
		assertFalse(config.newFeaturesOff);
		assertTrue(config.foraging.done.advanced.record == off.getAsJsonObject("foraging").getAsJsonObject("done").getAsJsonObject("advanced").get("record").getAsBoolean(), "recording isn't part of it");
		setup.undo();
		assertEquals(off, SettingsJson.read(config));
		setup.undo();
		assertEquals(before, SettingsJson.read(config));
		assertEquals("Nothing to undo", setup.undoText());
		setup.undo();
		assertEquals(before, SettingsJson.read(config));
	}

	/** Panels hold on to their position, so the object has to stay the same one. */
	@Test
	void aPanelThatWasMovedGoesBack() {
		ModConfig config = Defaults.fresh();
		PanelPosition level = config.foraging.tracker.levelPosition;
		Setup setup = setup(config);
		setup.useRecommended();
		JsonObject moved = new JsonObject();
		moved.addProperty("x", 300);
		moved.add("parent", com.google.gson.JsonNull.INSTANCE);
		SettingsJson.write(moved, level);
		JsonObject before = SettingsJson.read(config);
		setup.useRecommended();
		assertNotEquals(before, SettingsJson.read(config));
		setup.undo();
		assertEquals(before, SettingsJson.read(config));
		assertSame(level, config.foraging.tracker.levelPosition);
	}

	@Test
	void changesNothingIfItCannotSaveHowItWas() throws Exception {
		ModConfig config = mine();
		JsonObject before = SettingsJson.read(config);
		Files.writeString(dir.resolve("file"), "");
		new Setup(config, dir.resolve("file/undo.json"), () -> { }, chat::add).turnAllOff();
		assertEquals(before, SettingsJson.read(config));
	}

	private ConfigFile<ModConfig> file() {
		return new ConfigFile<>(dir.resolve("config.json"), ModConfig.class, SettingsUpgrade::upgrade, Defaults::fresh);
	}

	@Test
	void whatALaterVersionAddsStartsOffToo() throws Exception {
		for (boolean off : new boolean[] {true, false}) {
			ModConfig config = Defaults.fresh();
			config.newFeaturesOff = off;
			config.foraging.helpers.seaLumies = true;
			JsonObject saved = SettingsJson.read(config);
			saved.getAsJsonObject("foraging").getAsJsonObject("helpers").remove("lushlilac"); // As if this one is new.
			Files.writeString(dir.resolve("config.json"), saved.toString());
			ConfigFile<ModConfig> file = file();
			file.config().repair();
			setup(file.config()).turnOffWhatIsNew(file.asLoaded());
			assertEquals(!off, file.config().foraging.helpers.lushlilac);
			assertTrue(file.config().foraging.helpers.seaLumies, "the rest stays");
		}
	}

	/** Whoever already played keeps their own, also what differs from the recommended setup. */
	@Test
	void whoAlreadyHasSettingsKeepsThem() throws Exception {
		ModConfig config = mine();
		config.foraging.trees.highlight = true;
		config.foraging.sweepArea.show = false;
		JsonObject saved = SettingsJson.read(config);
		saved.getAsJsonObject("foraging").getAsJsonObject("levels").addProperty("rank", true); // From rc6. It is gone.
		Files.writeString(dir.resolve("config.json"), saved.toString());
		ModConfig loaded = file().config();
		assertTrue(loaded.foraging.trees.highlight);
		assertContains(SettingsJson.read(config), SettingsJson.read(loaded));
	}

	@Test
	void newPlayersGetTheRecommendedSetup() {
		JsonObject recommended = Defaults.read();
		assertContains(recommended, SettingsJson.read(file().config()));
		// Nothing may be missing there, or its default would come from somewhere else.
		assertEquals(MakeDefaults.from(null).toString().replaceAll(":(\"[^\"]*\"|[^,{}]+)", ""), recommended.toString().replaceAll(":(\"[^\"]*\"|[^,{}]+)", ""), "run gradlew makeDefaults");
	}

	@Test
	void theRecommendedPanelsFitOnASmallScreen() {
		assertEquals(List.of(), MakeDefaults.farPanels(Defaults.fresh()));
	}

	private static void assertContains(JsonObject expected, JsonObject actual) {
		expected.entrySet().forEach(entry -> {
			if (entry.getValue().isJsonObject()) assertContains(entry.getValue().getAsJsonObject(), actual.getAsJsonObject(entry.getKey()));
			else assertEquals(entry.getValue(), actual.get(entry.getKey()), entry.getKey());
		});
	}

	/** Every value that rc2 saved, each different from the usual one, comes through a start and a save. */
	@Test
	void savedSettingsStayAsTheyAre() throws Exception {
		JsonObject saved = SettingsJson.read(mine());
		change(saved);
		saved.addProperty("welcomed", true); // rc2 had this one.
		saved.remove("askSetup");
		saved.remove("newFeaturesOff");
		Files.writeString(dir.resolve("config.json"), saved.toString());
		ConfigFile<ModConfig> file = file();
		file.config().repair();
		file.config().foraging.colors.tick();
		file.save();
		JsonObject after = SettingsJson.read(file().config());
		saved.remove("welcomed");
		assertContains(saved, after);
		assertFalse(file.config().askSetup);
		assertFalse(file.config().newFeaturesOff);
	}

	/** Other values, but valid ones. */
	private static void change(JsonObject json) {
		for (var entry : List.copyOf(json.entrySet())) {
			var value = entry.getValue();
			if (value.isJsonObject()) change(value.getAsJsonObject());
			else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) json.addProperty(entry.getKey(), !value.getAsBoolean());
			else if (List.of("x", "y").contains(entry.getKey())) json.addProperty(entry.getKey(), value.getAsInt() + 7);
		}
	}

	@Test
	void theRecommendedSetupHasNothingPersonal() throws Exception {
		ModConfig config = mine();
		config.foraging.colors.next.picture = "me.at.home";
		config.foraging.colors.looks.mangrove = "cherry_log";
		config.foraging.islandStats.fig = "1 / 2 / 3";
		Path file = dir.resolve("theirs.json");
		Files.writeString(file, SettingsJson.text(SettingsJson.read(config)));
		String before = Files.readString(file);
		JsonObject made = MakeDefaults.from(file);
		assertEquals(before, Files.readString(file));
		String text = made.toString();
		for (String personal : List.of("my picture", "me.at.home", "record", "askSetup", "version", "\"ask\"")) assertFalse(text.contains(personal), personal);
		assertTrue(text.contains("cherry_log") && text.contains("1 / 2 / 3") && text.contains("0:1:2:3:4"));
		assertTrue(text.contains("\"parent\":null"), "a panel that hangs from the screen");
	}
}
