package ollie.highblock.core.sound;

import com.google.gson.annotations.Expose;

import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorBoolean;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorButton;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorDropdown;
import io.github.notenoughupdates.moulconfig.annotations.ConfigEditorSlider;
import io.github.notenoughupdates.moulconfig.annotations.ConfigOption;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;

/** One short sound that tells me something, on the settings screen. Only I hear it, and it is equally loud everywhere. */
public class SoundCue {
	@Expose
	@ConfigOption(name = "On", desc = "Play this sound")
	@ConfigEditorBoolean
	public boolean on = true;

	@Expose
	@ConfigOption(name = "Sound", desc = "All of them come with Minecraft, so your texture pack can change them")
	@ConfigEditorDropdown
	public CueSound sound;

	@Expose
	@ConfigOption(name = "Volume", desc = "In percent. Minecraft's master volume comes on top of this")
	@ConfigEditorSlider(minValue = 0, maxValue = 100, minStep = 5)
	public int volume = 50;

	@Expose
	@ConfigOption(name = "Pitch", desc = "In percent. Lower is deeper")
	@ConfigEditorSlider(minValue = 50, maxValue = 200, minStep = 5)
	public int pitch = 100;

	@ConfigOption(name = "Try it", desc = "Plays it once")
	@ConfigEditorButton(buttonText = "Play")
	public transient Runnable tryIt = this::sound;

	/** For Gson. repair() fills in the rest. */
	private SoundCue() {
	}

	public SoundCue(boolean on, CueSound sound, int volume, int pitch) {
		this.on = on;
		this.sound = sound;
		this.volume = volume;
		this.pitch = pitch;
	}

	/** Someone may have edited the file. */
	public void repair(CueSound usual) {
		if (sound == null) sound = usual;
		volume = Math.clamp(volume, 0, 100);
		pitch = Math.clamp(pitch, 50, 200);
	}

	public void play() {
		if (on) sound();
	}

	private void sound() {
		if (volume > 0) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound.event(), pitch / 100f, volume / 100f));
	}
}
