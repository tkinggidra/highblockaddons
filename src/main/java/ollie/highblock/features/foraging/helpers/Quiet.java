package ollie.highblock.features.foraging.helpers;

import ollie.highblock.core.Island;
import ollie.highblock.features.foraging.TreeType;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;

/** Keeps sounds and falling logs away that only get in the way. Only for me: nothing goes to the server. */
class Quiet {
	private static final float FUSION_VOLUME = 20;

	private final HelpersConfig config;
	private Island island;

	Quiet(HelpersConfig config) {
		this.config = config;
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> client.getSoundManager().addListener((sound, events, range) -> {
			// It tells us just before it starts, so we stop it right after.
			if (isMuted(sound.getIdentifier().getPath(), sound.getVolume())) client.schedule(() -> client.getSoundManager().stop(sound));
		}));
	}

	private boolean isMuted(String sound, float volume) {
		return island != null && isMuted(config, sound, volume);
	}

	static boolean isMuted(HelpersConfig config, String sound, float volume) {
		if (!config.mute) return false;
		if (sound.equals("entity.creaking.death") || sound.startsWith("entity.phantom.")) return true;
		// The fusion machine sets off a very loud rocket. Real ones are far quieter.
		return sound.startsWith("entity.firework_rocket.blast") && volume >= FUSION_VOLUME;
	}

	void tick(ClientLevel level, Island now) {
		island = now;
		if (level == null || island == null || island == Island.THE_PARK || !config.hideFallingLogs) return; // In the Park nothing falls.
		for (Entity entity : level.entitiesForRendering()) {
			if (entity instanceof Display.BlockDisplay display && display.getViewRange() > 0 && isTree(display.getBlockState())) display.setViewRange(0);
		}
	}

	private boolean isTree(BlockState state) {
		return TreeType.of(island, state.getBlock()) != null || state.is(BlockTags.LEAVES);
	}
}
