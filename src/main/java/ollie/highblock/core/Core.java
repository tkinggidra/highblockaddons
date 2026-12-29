package ollie.highblock.core;

import java.nio.file.Path;

import ollie.highblock.core.highlight.Highlights;
import ollie.highblock.core.panel.Panels;

/**
 * Everything a feature can use. A feature gets this when it starts, and never talks to another feature.
 *
 * @param folder where the mod keeps its settings and pictures
 * @param data   where features keep what they counted, each in its own folder. The same place, except with the test kit
 */
public record Core(Path folder, Path data, GeneralConfig general, ConfigFile<?> config, IslandDetector islands,
		ProfileDetector profiles, PriceService prices, Panels panels, Highlights highlights) {
}
