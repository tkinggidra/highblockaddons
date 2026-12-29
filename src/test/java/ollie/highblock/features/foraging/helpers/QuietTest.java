package ollie.highblock.features.foraging.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class QuietTest {
	private final HelpersConfig config = new HelpersConfig();

	@Test
	void mutesOnlyWhatIsInTheWay() {
		assertTrue(Quiet.isMuted(config, "entity.creaking.death", 1));
		assertTrue(Quiet.isMuted(config, "entity.phantom.flap", 1));
		assertTrue(Quiet.isMuted(config, "entity.firework_rocket.blast_far", 20));
		assertFalse(Quiet.isMuted(config, "entity.firework_rocket.blast", 3));
		assertFalse(Quiet.isMuted(config, "block.wood.break", 20));

		config.mute = false;
		assertFalse(Quiet.isMuted(config, "entity.creaking.death", 1));
		assertFalse(Quiet.isMuted(config, "entity.phantom.flap", 1));
		assertFalse(Quiet.isMuted(config, "entity.firework_rocket.blast", 20));
	}

	@Test
	void takesOverTheOldSwitches() {
		config.muteTrees = config.mutePhantoms = config.muteFusion = false;
		config.repair();
		assertFalse(config.mute);
		config.mute = true;
		config.repair(); // Only once.
		assertTrue(config.mute);
		assertNull(config.muteTrees);
	}

	@Test
	void readsTheStandOfATree() {
		assertEquals(new TreeProgress.Progress("FIG", 88), TreeProgress.read("FIG TREE 88%"));
		assertNull(TreeProgress.read("FIG TREE"));
	}
}
