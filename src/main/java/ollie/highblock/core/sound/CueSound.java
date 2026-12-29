package ollie.highblock.core.sound;

import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Minecraft's own sounds that are short, and that no log breaks with. */
public enum CueSound {
	BELL("Bell", SoundEvents.NOTE_BLOCK_BELL),
	CHIME("Chime", SoundEvents.NOTE_BLOCK_CHIME),
	HARP("Harp", SoundEvents.NOTE_BLOCK_HARP),
	FLUTE("Flute", SoundEvents.NOTE_BLOCK_FLUTE),
	VIBRAPHONE("Vibraphone", SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE),
	XYLOPHONE("Xylophone", SoundEvents.NOTE_BLOCK_XYLOPHONE),
	BASS("Bass", SoundEvents.NOTE_BLOCK_BASS),
	TICK("Tick", SoundEvents.NOTE_BLOCK_HAT);

	private final String text;
	private final Holder<SoundEvent> event;

	CueSound(String text, Holder<SoundEvent> event) {
		this.text = text;
		this.event = event;
	}

	SoundEvent event() {
		return event.value();
	}

	/** The name on the settings screen. */
	@Override
	public String toString() {
		return text;
	}
}
