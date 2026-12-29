package ollie.highblock.features.foraging.sessions;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

public class SessionsConfig {
	@Expose
	@ConfigOption(name = "First 250 trees of the day", desc = "On the level panel, until you have them. Counts since midnight in New York")
	@ConfigEditorBoolean
	public boolean dailyTrees = false;

	@Expose
	@ConfigOption(name = "Time between trees", desc = "In the recap and /highblock history")
	@ConfigEditorBoolean
	public boolean wasted = true;
}
