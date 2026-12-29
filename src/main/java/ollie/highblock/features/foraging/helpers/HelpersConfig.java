package ollie.highblock.features.foraging.helpers;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.annotations.Accordion;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import ollie.highblock.core.KeySetting;
import ollie.highblock.core.ToggleKey;
import ollie.highblock.core.highlight.HighlightColors;
import ollie.highblock.core.sound.CueSound;
import ollie.highblock.core.sound.SoundCue;
import ollie.highblock.features.foraging.TagStyle;

/** The settings page for everything on the foraging islands that isn't a tree. */
public class HelpersConfig {
	private static final int LUMIES = 0x6040E0FF, LILAC = 0x60FF7AE0, VEILSHROOM = 0x60FF3050, HIVE = 0x30FFD23C;
	private static final int HIVE_TAG = 70;

	@Expose
	@ConfigOption(name = "Tree progress", desc = "How far your tree is, above the crosshair")
	@ConfigEditorBoolean
	public boolean treeProgress = true;

	@Expose
	@ConfigOption(name = "Which part first", desc = "Says which part of a tree to cut first. Open the menu of Swoop once and it says so before your first hit")
	@ConfigEditorBoolean
	public boolean styleTip = true;

	@Expose
	@ConfigOption(name = "Growing back", desc = "Hit a tree too early and see how long it still takes")
	@ConfigEditorBoolean
	public boolean regrowTip = true;

	@Expose
	@ConfigOption(name = "TIMBER alert", desc = "Big text when you felled the entire tree")
	@ConfigEditorBoolean
	public boolean timberAlert = true;

	@Expose
	@ConfigOption(name = "TIMBER", desc = "With the TIMBER alert")
	@Accordion
	public SoundCue timberSound = new SoundCue(true, CueSound.XYLOPHONE, 50, 100);

	@Expose
	@ConfigOption(name = "Rare drop alert", desc = "Big text for drops of 1% or less, and for dyes")
	@ConfigEditorBoolean
	public boolean dropAlert = true;

	@Expose
	@ConfigOption(name = "Tree mob alert", desc = "Big text when a mob falls from your tree. Dreadwings are the rare ones")
	@ConfigEditorDropdown
	public MobAlert mobAlert = MobAlert.DREADWING;

	@Expose
	@ConfigOption(name = "Rare drop or mob", desc = "With the rare drop and tree mob alerts")
	@Accordion
	public SoundCue rareSound = new SoundCue(true, CueSound.CHIME, 60, 100);

	@KeySetting
	@ConfigOption(name = "Honeyhive guide", desc = "In Torrhus Canyon: leads you to the closest full hive, then the next. Again to stop")
	public transient ToggleKey hiveKey;

	@Expose
	@ConfigOption(name = "Line to the next hive", desc = "From your crosshair, while the guide is on")
	@ConfigEditorBoolean
	public boolean hiveLine = true;

	@Expose
	@ConfigOption(name = "Next honeyhive", desc = "The line and the text have this colour too")
	@Accordion
	public HighlightColors hiveLook = new HighlightColors(HIVE);

	@Expose
	@ConfigOption(name = "Next honeyhive", desc = "The text above it")
	@Accordion
	public TagStyle hiveTag = TagStyle.ofSize(HIVE_TAG);

	@Expose
	@ConfigOption(name = "Queen Bee alert", desc = "Big text when a hive is full again at once")
	@ConfigEditorBoolean
	public boolean queenBee = true;

	@Expose
	@ConfigOption(name = "Honeyhives are back", desc = "When all are full again, on any island. Also says it in chat")
	@Accordion
	public SoundCue hiveSound = new SoundCue(true, CueSound.CHIME, 50, 100);

	@Expose
	@ConfigOption(name = "Ruby veilshrooms", desc = "Marks them in Torrhus Canyon")
	@ConfigEditorBoolean
	public boolean veilshrooms = true;

	@Expose
	@ConfigOption(name = "Ruby veilshrooms", desc = "In Torrhus Canyon")
	@Accordion
	public HighlightColors veilshroomLook = new HighlightColors(VEILSHROOM);

	@Expose
	@ConfigOption(name = "Sea lumies", desc = "Marks them in the water of Moonglade Marsh")
	@ConfigEditorBoolean
	public boolean seaLumies = true;

	@Expose
	@ConfigOption(name = "At least this many", desc = "Leaves out spots with fewer together")
	@ConfigEditorSlider(minValue = 1, maxValue = 4, minStep = 1)
	public int seaLumiesCount = 3;

	@Expose
	@ConfigOption(name = "Sea lumies", desc = "In Moonglade Marsh")
	@Accordion
	public HighlightColors lumiesLook = new HighlightColors(LUMIES);

	@Expose
	@ConfigOption(name = "Lushlilac", desc = "Marks the bushes in Moonglade Marsh")
	@ConfigEditorBoolean
	public boolean lushlilac = true;

	@Expose
	@ConfigOption(name = "Lushlilac", desc = "In Moonglade Marsh")
	@Accordion
	public HighlightColors lilacLook = new HighlightColors(LILAC);

	@Expose
	@ConfigOption(name = "Beacon alert", desc = "Says when it can be tuned again. Needs its line in your tab list")
	@ConfigEditorBoolean
	public boolean beaconAlert = true;

	@Expose
	@ConfigOption(name = "Beacon ready", desc = "With the beacon alert")
	@Accordion
	public SoundCue beaconSound = new SoundCue(true, CueSound.FLUTE, 50, 100);

	@Expose
	@ConfigOption(name = "Beacon tuning", desc = "Shows which colour, speed and pitch it needs. You click them yourself")
	@ConfigEditorBoolean
	public boolean beaconTuning = true;

	@Expose
	@ConfigOption(name = "Buff of the day", desc = "What Lottery and Beekeeper give you today")
	@ConfigEditorBoolean
	public boolean buff = true;

	@Expose
	@ConfigOption(name = "Beacon boost", desc = "What the beacon gives you now. The time left is a guess")
	@ConfigEditorBoolean
	public boolean beaconBoost = true;

	@Expose
	@ConfigOption(name = "Contest", desc = "On the buffs panel: your points, the time left and the next bracket")
	@ConfigEditorBoolean
	public boolean contestTimer = true;

	@Expose
	@ConfigOption(name = "Axe ability", desc = "When it is ready again. Learned when you use it")
	@ConfigEditorBoolean
	public boolean axe = true;

	@Expose
	@ConfigOption(name = "Short contest messages", desc = "Agatha and Miria say it on one line")
	@ConfigEditorBoolean
	public boolean sisters = true;

	@Expose
	@ConfigOption(name = "Perk levels on the icons", desc = "Green means it is at its highest")
	@ConfigEditorBoolean
	public boolean heartLevels = true;

	@Expose
	@ConfigOption(name = "Upgrades you can pay", desc = "Next to the menu")
	@ConfigEditorBoolean
	public boolean heartMenu = true;

	@Expose
	@ConfigOption(name = "Coins per coupon", desc = "In the shops of Agatha and Miria: what gives most")
	@ConfigEditorBoolean
	public boolean couponPrices = true;

	@Expose
	@ConfigOption(name = "Mute the noise", desc = "Falling trees, phantoms and the fusion machine")
	@ConfigEditorBoolean
	public boolean mute = true;

	@Expose
	@ConfigOption(name = "Hide falling logs", desc = "Logs and leaves that float away from a felled tree")
	@ConfigEditorBoolean
	public boolean hideFallingLogs = true;

	@Expose
	@ConfigOption(name = "Tree is too tough", desc = "Shows it once a minute at most")
	@ConfigEditorBoolean
	public boolean hideTooTough = true;

	@Expose
	@ConfigOption(name = "Tree is regenerating", desc = "Only in chat. Growing back still tells you")
	@ConfigEditorBoolean
	public boolean hideRegrowing = false;

	@Expose
	@ConfigOption(name = "Daily buffs while elsewhere", desc = "Lottery and Beekeeper, when you are not on a foraging island")
	@ConfigEditorBoolean
	public boolean hideBuffsElsewhere = true;

	/** Before 0.0.22 each had its own switch. Null once they are taken over. */
	@Expose
	public Boolean muteTrees;
	@Expose
	public Boolean mutePhantoms;
	@Expose
	public Boolean muteFusion;

	/** Someone may have edited the file. */
	public void repair() {
		if (muteTrees != null || mutePhantoms != null || muteFusion != null) {
			mute = Boolean.TRUE.equals(muteTrees) || Boolean.TRUE.equals(mutePhantoms) || Boolean.TRUE.equals(muteFusion);
			muteTrees = mutePhantoms = muteFusion = null;
		}
		if (lumiesLook == null) lumiesLook = new HighlightColors(LUMIES);
		lumiesLook.repair(() -> LUMIES);
		if (lilacLook == null) lilacLook = new HighlightColors(LILAC);
		lilacLook.repair(() -> LILAC);
		if (veilshroomLook == null) veilshroomLook = new HighlightColors(VEILSHROOM);
		veilshroomLook.repair(() -> VEILSHROOM);
		if (hiveLook == null) hiveLook = new HighlightColors(HIVE);
		hiveLook.repair(() -> HIVE);
		if (hiveTag == null) hiveTag = TagStyle.ofSize(HIVE_TAG);
		hiveTag.repair();
		if (hiveSound == null) hiveSound = new HelpersConfig().hiveSound;
		hiveSound.repair(CueSound.CHIME);
		if (mobAlert == null) mobAlert = MobAlert.DREADWING;
		if (rareSound == null) rareSound = new HelpersConfig().rareSound;
		rareSound.repair(CueSound.CHIME);
		if (timberSound == null) timberSound = new HelpersConfig().timberSound;
		timberSound.repair(CueSound.XYLOPHONE);
		if (beaconSound == null) beaconSound = new HelpersConfig().beaconSound;
		beaconSound.repair(CueSound.FLUTE);
		seaLumiesCount = Math.clamp(seaLumiesCount, 1, 4);
	}
}
