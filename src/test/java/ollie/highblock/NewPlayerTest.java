package ollie.highblock;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import ollie.highblock.core.ConfigFile;
import ollie.highblock.features.foraging.GiftMessages;
import ollie.highblock.features.foraging.SweepMessages;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Someone who installs the mod for the first time. */
class NewPlayerTest {
	@TempDir
	Path dir;

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void startsCalm() {
		ModConfig config = new ConfigFile<>(dir.resolve("config.json"), ModConfig.class, SettingsUpgrade::upgrade, Defaults::fresh).config();
		config.repair();
		assertTrue(config.foraging.tracker.show && config.foraging.tracker.onlyChopping, "the panels only show while chopping");
		assertEquals(GiftMessages.COMPACT, config.foraging.chat.gifts);
		assertEquals(SweepMessages.COMPACT, config.foraging.chat.sweep, "hidden, a new player would think that Hypixel stopped sending them");
		assertFalse(config.foraging.done.advanced.record, "nobody asked for 20 MB of research");
		assertTrue(config.foraging.sweepArea.show && config.foraging.trees.stats && config.foraging.done.show);
		assertFalse(config.foraging.trees.highlight || config.foraging.trees.tags || config.foraging.trees.next || config.foraging.helpers.beaconAlert);
		assertFalse(config.newFeaturesOff);
		assertFalse(config.foraging.chat.savedLine);
	}

	/** My name, folders and address have no business in what others install. */
	@Test
	void nothingInTheModIsAboutMyComputer() throws Exception {
		try (Stream<Path> all = Files.walk(Path.of("src/main"))) {
			for (Path file : all.filter(one -> one.toString().matches(".*\\.(java|json|accesswidener|fsh|vsh)")).toList()) {
				String text = Files.readString(file);
				for (String mine : List.of("C:\\\\Users", "C:/Users", "P:\\\\", "P:/", "@gmail", "AppData")) assertFalse(text.contains(mine), file + " has " + mine);
			}
		}
	}

	/** Every address in the code, so that a new one can't come in unnoticed. */
	@Test
	void onlyTalksToTheSitesInTheReadme() throws Exception {
		try (Stream<Path> all = Files.walk(Path.of("src/main/java"))) {
			for (Path file : all.filter(one -> one.toString().endsWith(".java")).toList()) {
				for (String part : Files.readString(file).split("https?://")) {
					if (part.startsWith("package ")) continue;
					assertTrue(part.startsWith("api.hypixel.net\"") || part.startsWith("sky.coflnet.com") || part.startsWith("api.github.com\"") || part.startsWith("github.com/tkinggidra/highblockaddons\"") || part.startsWith("api.\" and the name of their site"), file + " has https://" + part.lines().findFirst().orElse(""));
				}
			}
		}
	}
}
