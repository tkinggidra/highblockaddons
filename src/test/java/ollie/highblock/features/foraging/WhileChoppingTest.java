package ollie.highblock.features.foraging;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WhileChoppingTest {
	@Test
	void showsWhileItIsOfUse() {
		assertTrue(WhileChopping.useful(true, null, false));
		assertTrue(WhileChopping.useful(false, 29_000L, false));
		assertTrue(WhileChopping.useful(false, null, true));
		assertFalse(WhileChopping.useful(false, 30_000L, false));
		assertFalse(WhileChopping.useful(false, null, false));
	}
}
