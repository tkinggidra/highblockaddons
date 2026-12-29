package ollie.highblock.core;

import java.net.URI;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;
import ollie.highblock.core.panel.BoldText;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;

/**
 * The settings every feature shares. MoulConfig finds them by their annotations and draws a line for each.
 * "@Expose" means it is saved; "transient" that it isn't.
 */
public class GeneralConfig {
	@Expose
	@ConfigOption(name = "Price of items", desc = "Which price counts, everywhere in the mod")
	@ConfigEditorDropdown
	public PriceSource prices = PriceSource.INSTANT_SELL;

	@Expose
	@ConfigOption(name = "Auction prices", desc = "What items not on the bazaar sold for lately, from SkyCofl")
	@ConfigEditorBoolean
	public boolean auctionPrices = true;

	@ConfigOption(name = "Prices provided by SkyCofl", desc = "sky.coflnet.com/data")
	@ConfigEditorButton(buttonText = "Open")
	public transient Runnable openSkyCofl = () -> openLink("https://sky.coflnet.com/data");

	/** The game asks first. */
	public static void openLink(String address) {
		ConfirmLinkScreen.confirmLinkNow(Minecraft.getInstance().gui.screen(), URI.create(address));
	}

	@Expose
	@ConfigOption(name = "Look for new versions", desc = "Asks GitHub when the game starts. It never installs anything")
	@ConfigEditorBoolean
	public boolean checkVersion = true;

	/** The newest version that the chat told me about, so it says so only once. */
	@Expose
	public String toldVersion;

	@Expose
	@ConfigOption(name = "Bold text on panels", desc = "Numbers: trees, coins and profit stand out on the panels")
	@ConfigEditorDropdown
	public BoldText boldText = BoldText.NUMBERS;

	@Expose
	@ConfigOption(name = "Pause the clock after", desc = "Seconds without a hit. Coins and trees per hour then stand still")
	@ConfigEditorSlider(minValue = 10, maxValue = 300, minStep = 5)
	public int pauseAfterSeconds = 60;

	@ConfigOption(name = "Move the panels", desc = "Drag them, make them bigger, choose what they hang from")
	@ConfigEditorButton(buttonText = "Edit")
	public transient Runnable editLayout = () -> { };

	@KeySetting
	@ConfigOption(name = "Open the settings", desc = "The same keys as in Options > Controls")
	public transient ToggleKey settingsKey;

	@KeySetting
	@ConfigOption(name = "Move the panels", desc = "Opens the layout editor")
	public transient ToggleKey layoutKey;
}
