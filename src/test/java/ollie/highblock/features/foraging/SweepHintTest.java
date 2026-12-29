package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

class SweepHintTest {
	private final ForagingConfig.ChatPage config = new ForagingConfig.ChatPage();
	private int saves;

	@BeforeAll
	static void start() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private SweepHint launch() {
		return new SweepHint(config, () -> saves++);
	}

	private static int said(SweepHint hint, int trees) {
		int said = 0;
		for (int i = 0; i < trees; i++) if (hint.onGift(TreeType.FIG)) said++;
		return said;
	}

	@Test
	void onceAfterThreeTreesAndNeverAgain() {
		SweepHint hint = launch();
		assertEquals(0, said(hint, 2));
		assertEquals(1, said(hint, 20));
		assertEquals(1, saves);
		assertEquals(0, said(launch(), 20), "not after a restart either");
	}

	@Test
	void notIfTheyAreOnOrIDontWantIt() {
		SweepHint hint = launch();
		hint.onSweep();
		assertEquals(0, said(hint, 20));
		config.sweepHint = false;
		assertEquals(0, said(launch(), 20));
	}
}
