package ollie.highblock.features.foraging.helpers;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ollie.highblock.core.Guard;
import ollie.highblock.core.ChatText;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;

/** The level of each perk on its icon in the Heart of the Forest. */
class HeartIcons {
	private static final Pattern LEVEL = Pattern.compile("Level (\\d+)(?:/(\\d+))?.*");
	/** What a perk costs that I don't have yet. It already says "Level 1/50". */
	private static final Pattern LOCKED = Pattern.compile("\\d+ Tokens? of the Forest");
	private static final int WHITE = 0xFFFFFFFF, GREEN = 0xFF6CFF6C;
	private static final int SLOT = 17, TEXT_HEIGHT = 8;

	/** @param max whether it can't go higher */
	record Level(int level, boolean max) {
	}

	private HeartIcons() {
	}

	static void register(HelpersConfig config) {
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (!(screen instanceof AbstractContainerScreen<?> menu) || !ChatText.plain(screen.getTitle()).equals("Heart of the Forest")) return;
			ScreenEvents.afterForeground(screen).register((s, graphics, mouseX, mouseY, time) -> Guard.run("the heart's levels", () -> {
				if (!config.heartLevels) return;
				for (Slot slot : menu.getMenu().slots) {
					var lore = slot.getItem().get(DataComponents.LORE);
					Level level = lore == null ? null : read(lore.lines().stream().map(ChatText::plain).toList());
					if (level == null) continue;
					String text = String.valueOf(level.level());
					graphics.text(client.font, text, menu.leftPos + slot.x + SLOT - client.font.width(text), menu.topPos + slot.y + SLOT - TEXT_HEIGHT, level.max() ? GREEN : WHITE);
				}
			}));
		});
	}

	/** Null if it is no perk with levels, or if I don't have it. */
	static Level read(List<String> lore) {
		if (lore.stream().anyMatch(line -> LOCKED.matcher(line.strip()).matches())) return null;
		for (String line : lore) {
			Matcher level = LEVEL.matcher(line.strip());
			if (!level.matches()) continue;
			int now = Integer.parseInt(level.group(1));
			// At the highest level it no longer says how many there are.
			return new Level(now, level.group(2) == null || now >= Integer.parseInt(level.group(2)));
		}
		return null;
	}
}
