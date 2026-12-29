package ollie.highblock;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ollie.highblock.core.UndoFile;
import ollie.highblock.core.Updates;
import ollie.highblock.core.menu.Menu;
import ollie.highblock.core.menu.MenuLine;
import ollie.highblock.core.mods.KnownMods;
import ollie.highblock.core.mods.OtherMod;
import ollie.highblock.features.foraging.insights.Overlap;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Turning off features of other mods, with stand-ins for those mods. */
class OtherModsTest {
	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Private with setters, as in SkyHanni. */
	public static class Settings {
		private final Foraging foraging = new Foraging();
	}

	public static class Foraging {
		private boolean mutePhantoms = true;
		private boolean muteFusionMachine;
		private final Beacon foragingBeacon = new Beacon();
		private String honeyhiveReminder = "not what we expect";
		private int setterUsed;

		public void setMutePhantoms(boolean on) {
			setterUsed++;
			mutePhantoms = on;
		}
	}

	public static class Beacon {
		public boolean enabled = true;
		public Object beaconAlert = true; // No simple switch.
	}

	private final Settings theirs = new Settings();
	private int saved;
	private boolean breaks;
	private final List<String> shown = new ArrayList<>();
	private final List<String> chat = new ArrayList<>();
	private final ModConfig config = new ModConfig();
	@TempDir
	private Path folder;

	private OtherMods others(String version) {
		OtherMod mod = new OtherMod("SkyHanni", version, "9.7", new OtherMod.Access() {
			@Override
			public Object settings() {
				return theirs;
			}

			@Override
			public void change(OtherMod.Change how) throws ReflectiveOperationException {
				if (breaks) throw new NoSuchMethodError("a new version");
				how.on(theirs);
				saved++;
			}

			@Override
			public void show(String search) {
				shown.add(search);
			}
		});
		return new OtherMods(Map.of(KnownMods.SKYHANNI, mod), config.foraging, new UndoFile(folder.resolve("undo-mods.json")), line -> chat.add(line.getString()));
	}

	private static List<String> names(OtherMods others) {
		return others.twice().stream().map(others::name).toList();
	}

	@Test
	void onlyWhatBothDo() {
		OtherMods others = others("9.7.0");
		assertEquals(List.of("SkyHanni: Mute phantoms", "SkyHanni: Beacon solver", "SkyHanni: Beacon alert"), names(others));
		config.foraging.helpers.mute = false;
		assertEquals(List.of("SkyHanni: Beacon solver", "SkyHanni: Beacon alert"), names(others));
		assertEquals(0, saved, "looking changes nothing");
	}

	@Test
	void nothingChangesBeforeISayYes() {
		OtherMods others = others("9.7.0");
		others.askAll();
		assertEquals(0, saved);
		assertTrue(chat.stream().anyMatch(line -> line.contains("SkyHanni: Mute phantoms")) && chat.stream().anyMatch(line -> line.contains("Turn off these 3")), chat.toString());
		// Something new came on after the list, so it stays on.
		theirs.foraging.muteFusionMachine = true;
		others.turnOffListed();
		assertFalse(theirs.foraging.mutePhantoms || theirs.foraging.foragingBeacon.enabled);
		assertTrue(theirs.foraging.muteFusionMachine);
		assertEquals(1, theirs.foraging.setterUsed, "their own setter goes first");
		assertEquals(true, theirs.foraging.foragingBeacon.beaconAlert, "not a simple switch, so I leave it");
		assertTrue(chat.stream().anyMatch(line -> line.contains("do it there") && line.contains("Beacon alert")), chat.toString());
	}

	@Test
	void undoAlsoAfterARestart() {
		theirs.foraging.foragingBeacon.enabled = false; // Was off already, so it stays off.
		OtherMods before = others("9.7.0");
		before.turnOff(before.twice().getFirst());
		assertFalse(theirs.foraging.mutePhantoms);
		assertEquals(1, saved);
		OtherMods after = others("9.7.0");
		assertEquals("Turns on the last one I turned off", after.undoText());
		after.undo();
		assertTrue(theirs.foraging.mutePhantoms);
		assertFalse(theirs.foraging.foragingBeacon.enabled);
		assertEquals("Nothing to undo", after.undoText());
	}

	@Test
	void changesNothingInAVersionIDontKnow() {
		OtherMods others = others("9.70.0");
		Overlap.Same phantoms = others.twice().getFirst();
		assertFalse(others.canTurnOff(phantoms));
		others.turnOff(phantoms);
		others.askAll();
		others.turnOffListed();
		assertEquals(0, saved);
		assertTrue(theirs.foraging.mutePhantoms);
		others.show(phantoms);
		assertEquals(List.of("Mute phantoms"), shown);
	}

	@Test
	void neverCrashes() throws Exception {
		breaks = true;
		OtherMods others = others("9.7.0");
		others.turnOff(others.twice().getFirst());
		assertTrue(theirs.foraging.mutePhantoms);
		assertEquals("Nothing to undo", others.undoText());
		breaks = false;
		Files.createDirectories(folder.resolve("undo-mods.json.new")); // Now the undo can't be saved.
		others.turnOff(others.twice().getFirst());
		assertTrue(theirs.foraging.mutePhantoms, "without an undo nothing may change");
	}

	@Test
	void onTheSettingsScreen() {
		OtherMods others = others("9.7.0");
		Setup setup = new Setup(config, folder.resolve("undo.json"), () -> { }, line -> { });
		Menu menu = SettingsMenu.create(config, setup, others, new Updates("1.0.0", null, config.general, () -> { }));
		MenuLine list = menu.find(OtherMods.PLACE);
		assertEquals(1 + 3 + 1, list.children().size());
		assertTrue(menu.find("islands/beaconTuning").description().startsWith("Also in SkyHanni. "));
		theirs.foraging.foragingBeacon.enabled = false;
		assertFalse(menu.find("islands/beaconTuning").description().startsWith("Also in"));
		for (Overlap.Same same : Overlap.all()) assertNotNull(menu.find(same.place()), same.place() + " is not on the settings screen");
		assertEquals(Overlap.all().size(), Overlap.all().stream().map(same -> same.mod() + same.path()).distinct().count());
	}
}
