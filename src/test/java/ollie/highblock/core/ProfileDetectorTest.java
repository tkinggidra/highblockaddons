package ollie.highblock.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

class ProfileDetectorTest {
	@Test
	void readsTheProfileAndNeverGuesses() {
		ProfileDetector profiles = new ProfileDetector();
		profiles.onMessage("Someone: You are playing on profile: Apple");
		profiles.onTabList(List.of("Area: Moonglade Marsh", "Other Profile: Lemon"));
		assertNull(profiles.current());

		profiles.onMessage("You are playing on profile: Papaya (Co-op)"); // As in a real log.
		assertEquals("Papaya", profiles.current());
		profiles.onMessage("Profile ID: 00000000-0000-0000-0000-000000000000");
		assertEquals("Papaya", profiles.current());
		profiles.onTabList(List.of(" Profile: Grapes"));
		assertEquals("Grapes", profiles.current());
		profiles.forget();
		assertNull(profiles.current());
	}
}
