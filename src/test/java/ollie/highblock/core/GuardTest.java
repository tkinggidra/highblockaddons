package ollie.highblock.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class GuardTest {
	@AfterEach
	void forget() {
		Guard.problems().clear(); // They are for the whole game, so the next test would see them.
	}

	@Test
	void oneBrokenPartDoesNotStopTheNext() {
		List<String> ran = new ArrayList<>();
		Guard.run("first", () -> Integer.parseInt("no number"));
		Guard.run("second", () -> ran.add("second"));
		assertEquals(List.of("second"), ran);
		assertInstanceOf(NumberFormatException.class, Guard.problems().get("first"));
		assertFalse(Guard.problems().containsKey("second"));
	}

	@Test
	void aQuestionGetsTheSafeAnswer() {
		assertEquals(true, Guard.ask("chat", true, () -> List.<Boolean>of().getFirst()));
		assertEquals(false, Guard.ask("chat", true, () -> false));
	}

	@Test
	void keepsTheFirstProblemOfAPart() {
		RuntimeException first = new IllegalStateException("first");
		Guard.run("part", () -> { throw first; });
		Guard.run("part", () -> { throw new IllegalStateException("second"); });
		assertSame(first, Guard.problems().get("part"));
	}
}
