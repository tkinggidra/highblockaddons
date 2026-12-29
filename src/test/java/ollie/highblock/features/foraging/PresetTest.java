package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

class PresetTest {
	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void onlyTurnsSwitches() {
		ForagingConfig config = new ForagingConfig();
		config.tracker.rows = 7;
		config.tracker.pace = false;
		List<Boolean> before = Preset.LEVELS.apply(config);
		assertTrue(config.tracker.levelPanel);
		assertFalse(config.tracker.show);
		assertEquals(7, config.tracker.rows);
		Preset.undo(config, before);
		assertTrue(config.tracker.show);
		assertFalse(config.tracker.pace);
	}

	@Test
	void everythingIsEverything() {
		ForagingConfig config = new ForagingConfig();
		Preset.SIMPLE.apply(config);
		Preset.EVERYTHING.apply(config);
		assertFalse(Preset.EVERYTHING.apply(config).contains(false));
	}
}
