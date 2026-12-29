package ollie.highblock;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import ollie.highblock.core.IslandDetector;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

class WelcomeTest {
	private boolean skyblock;
	private boolean missing;
	private final IslandDetector islands = new IslandDetector() {
		@Override
		public boolean onSkyblock() {
			return skyblock;
		}

		@Override
		public boolean isAreaMissing() {
			return missing;
		}
	};
	private final List<Component> chat = new ArrayList<>();
	private final AtomicInteger saves = new AtomicInteger();

	@Test
	void asksNewPlayersOnce() {
		ModConfig config = new ModConfig();
		config.askSetup = true;
		Welcome welcome = new Welcome(config, saves::incrementAndGet, islands, chat::add);
		for (int i = 0; i < 5; i++) welcome.tick();
		assertTrue(chat.isEmpty(), "said something outside SkyBlock");
		skyblock = true;
		for (int i = 0; i < 5; i++) welcome.tick();
		assertEquals(Setup.question().size(), chat.size());
		assertEquals(1, saves.get());
		String text = chat.toString();
		for (String command : List.of("/highblock setup recommended", "/highblock setup off")) assertTrue(text.contains(command), text);

		chat.clear();
		new Welcome(config, saves::incrementAndGet, islands, chat::add).tick(); // The next launch.
		assertTrue(chat.isEmpty());
	}

	@Test
	void neverAsksSomeoneWithSettings() {
		skyblock = true;
		new Welcome(new ModConfig(), saves::incrementAndGet, islands, chat::add).tick();
		assertTrue(chat.isEmpty());
	}

	@Test
	void saysOnceThatItCannotSeeTheIsland() {
		Welcome welcome = new Welcome(new ModConfig(), saves::incrementAndGet, islands, chat::add);
		missing = true;
		for (int i = 0; i < 5; i++) welcome.tick();
		assertEquals(1, chat.size());
		assertEquals(0, saves.get());
	}
}
