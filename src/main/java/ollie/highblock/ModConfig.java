package ollie.highblock;

import java.util.List;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.Config;
import io.github.notenoughupdates.moulconfig.Social;
import io.github.notenoughupdates.moulconfig.common.MyResourceLocation;
import io.github.notenoughupdates.moulconfig.common.text.StructuredText;

import ollie.highblock.core.GeneralConfig;
import ollie.highblock.core.PriceSource;
import ollie.highblock.core.Updates;
import ollie.highblock.core.highlight.HighlightConfig;
import ollie.highblock.core.panel.BoldText;
import ollie.highblock.features.foraging.ForagingConfig;

import net.fabricmc.loader.api.FabricLoader;

/** Everything on the settings screen, saved in config.json. Each feature adds one field here. */
public class ModConfig extends Config {
	@Expose
	public GeneralConfig general = new GeneralConfig();

	@Expose
	public HighlightConfig highlights = new HighlightConfig();

	@Expose
	public ForagingConfig foraging = new ForagingConfig();

	/** Which places the settings are in, see SettingsUpgrade. */
	@Expose
	public int version = SettingsUpgrade.VERSION;

	/** Someone who never had this mod: ask once how they want to start. */
	@Expose
	public boolean askSetup = false;

	/** Set by "Turn off all features": what a later version adds starts off too. */
	@Expose
	public boolean newFeaturesOff = false;

	@Override
	public StructuredText getTitle() {
		// The mod's name and version are only written down in gradle.properties.
		String name = FabricLoader.getInstance().getModContainer("highblock").orElseThrow().getMetadata().getName();
		return StructuredText.of("§6" + name + " " + HighBlock.version() + "§r by §bollie§r, config by §5Moulberry§r and §5nea89");
	}

	/** The small pictures at the top right. */
	@Override
	public List<Social> getSocials() {
		return List.of(new Social() {
			@Override
			public void onClick() {
				GeneralConfig.openLink(Updates.PAGE);
			}

			@Override
			public List<StructuredText> getTooltip() {
				return List.of(StructuredText.of("GitHub"));
			}

			@Override
			public MyResourceLocation getIcon() {
				return new MyResourceLocation("highblock", "github.png");
			}
		});
	}

	/** Someone may have edited the file, and Gson turns what it doesn't know into null. */
	void repair() {
		if (general == null) general = new GeneralConfig();
		if (general.prices == null) general.prices = PriceSource.INSTANT_SELL;
		if (general.boldText == null) general.boldText = BoldText.NUMBERS;
		general.pauseAfterSeconds = Math.clamp(general.pauseAfterSeconds, 10, 300);
		if (highlights == null) highlights = new HighlightConfig();
		highlights.repair();
		if (foraging == null) foraging = new ForagingConfig();
		foraging.repair();
	}
}
