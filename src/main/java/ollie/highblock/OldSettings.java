package ollie.highblock;

import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ollie.highblock.core.ModLog;
import ollie.highblock.core.PriceSource;
import ollie.highblock.core.panel.PanelPosition;
import ollie.highblock.features.foraging.ForagingConfig;
import ollie.highblock.features.foraging.Period;
import ollie.highblock.features.foraging.SweepMessages;
import ollie.highblock.features.foraging.Wood;

/** Takes over settings.json from before 0.0.6, the first time there is no config.json. The old file is left alone. */
final class OldSettings {
	private OldSettings() {
	}

	static ModConfig read(Path file) {
		ModConfig config = Defaults.fresh();
		if (!Files.exists(file)) return config;
		try {
			JsonObject old = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			ForagingConfig foraging = config.foraging;
			foraging.trees.highlight = old.get("show_highlight").getAsBoolean();
			foraging.chat.sweep = old.get("hide_sweep_messages").getAsBoolean() ? SweepMessages.HIDDEN : SweepMessages.COMPACT;
			if (!old.has("panel")) return config; // From before 0.0.4.

			JsonObject panel = old.getAsJsonObject("panel");
			foraging.tracker.show = panel.get("visible").getAsBoolean();
			foraging.tracker.position = new PanelPosition(panel.get("x").getAsInt(), panel.get("y").getAsInt());
			foraging.tracker.wood = panel.has("wood") ? Wood.valueOf(panel.get("wood").getAsString()) : Wood.ALL;
			foraging.tracker.period = panel.get("session").getAsBoolean() ? Period.SESSION : Period.TOTAL;
			foraging.tracker.grouped = panel.get("grouped").getAsBoolean();
			config.general.prices = PriceSource.valueOf(panel.get("prices").getAsString());
		} catch (Exception e) {
			ModLog.LOGGER.warn("Could not take over all of {}", file, e);
		}
		return config;
	}
}
