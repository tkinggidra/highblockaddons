package ollie.highblock.features.foraging.levels;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.annotations.Accordion;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import ollie.highblock.core.sound.CueSound;
import ollie.highblock.core.sound.SoundCue;

public class LevelsConfig {
	@Expose
	@ConfigOption(name = "Foraging level", desc = "On the level panel, also past 57, with XP per hour and the time to the next")
	@ConfigEditorBoolean
	public boolean level = true;

	@Expose
	@ConfigOption(name = "Gift milestones", desc = "On the level panel, when the next one is close")
	@ConfigEditorBoolean
	public boolean milestones = true;

	@Expose
	@ConfigOption(name = "Level up message", desc = "Past 57, where Hypixel stops. Only you see it")
	@ConfigEditorBoolean
	public boolean levelUp = true;

	@Expose
	@ConfigOption(name = "Level up", desc = "With the level up message")
	@Accordion
	public SoundCue sound = new SoundCue(true, CueSound.VIBRAPHONE, 60, 100);

	@Expose
	@ConfigOption(name = "Foraging weight", desc = "On the level panel: your logs, contests and milestones as one number. To start, open your Fig, Mangrove and Helix Log collections, the menus of Agatha and Miria, and the milestones at Swoop")
	@ConfigEditorBoolean
	public boolean weight = true;

	/** Someone may have edited the file. */
	public void repair() {
		if (sound == null) sound = new LevelsConfig().sound;
		sound.repair(CueSound.VIBRAPHONE);
	}
}
