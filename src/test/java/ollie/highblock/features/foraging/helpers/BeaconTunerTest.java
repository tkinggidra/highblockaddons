package ollie.highblock.features.foraging.helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

class BeaconTunerTest {
	private final BeaconTuner tuner = new BeaconTuner();

	/** The pane in the upper row moves every so many ticks, with a note. Mine never moves. */
	private void play(int every, int ticks, float pitch) {
		for (int i = 0; i < ticks; i++) {
			if (i > 0 && i % every == 0) tuner.onNote(pitch);
			tuner.look(new BeaconTuner.Look("lime", 10 + i / every % 7, 28, "red", "1", "Low"));
		}
	}

	@Test
	void saysWhatToChange() {
		play(30, 200, 1.4920635f);
		assertEquals(List.of("Colour: make it LIME (now red)", "Speed: make it 3 (now 1)", "Pitch: make it HIGH (now Low)"), tuner.lines());
	}

	@Test
	void knowsAllSpeeds() {
		int[] ticks = {50, 40, 30, 20, 10};
		for (int speed = 1; speed <= 5; speed++) {
			BeaconTuner tuner = new BeaconTuner();
			for (int i = 0; i < 300; i++) tuner.look(new BeaconTuner.Look("lime", 10 + i / ticks[speed - 1] % 7, 28, "lime", "1", "Low"));
			assertEquals(String.valueOf(speed), tuner.speed());
		}
	}

	@Test
	void waitsUntilItIsSure() {
		play(30, 50, 0.79f);
		assertNull(tuner.speed());
		assertEquals("Speed: listening...", tuner.lines().get(1));
	}

	@Test
	void ignoresNotesOfMyOwnRow() {
		for (int i = 0; i < 100; i++) {
			if (i > 0 && i % 10 == 0) tuner.onNote(0.0952381f);
			tuner.look(new BeaconTuner.Look("lime", 10, 28 + i / 10 % 7, "lime", "5", "Low"));
		}
		assertEquals("Pitch: listening...", tuner.lines().get(2));
		assertEquals("Colour: OK", tuner.lines().get(0));
	}

	@Test
	void readsTheMenu() {
		assertEquals("Light Blue", BeaconTuner.find(BeaconTuner.COLOR, List.of("", "Current color: Light Blue")));
		assertNull(BeaconTuner.find(BeaconTuner.SPEED, List.of("Click to change!")));
	}
}
