package ollie.highblock.features.foraging;

import java.util.function.BooleanSupplier;

import ollie.highblock.core.IslandDetector;
import ollie.highblock.core.Moment;
import ollie.highblock.core.panel.PanelHost;

import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;

/** Decides when the panels may show: on a foraging island, and only while they are of use. */
class WhileChopping {
	/** So they don't blink when I switch items between two trees. */
	private static final long AFTER_HIT_MS = 30_000;

	private final IslandDetector islands;
	private final BooleanSupplier only;
	private Moment lastHit;
	private boolean shows;

	/** @param only the setting: hide them when I'm not chopping */
	WhileChopping(IslandDetector islands, BooleanSupplier only) {
		this.islands = islands;
		this.only = only;
	}

	void onHit(Moment now) {
		lastHit = now;
	}

	/** Call every tick. */
	void tick(Minecraft client, Moment now) {
		boolean axe = client.player != null && client.player.getMainHandItem().is(ItemTags.AXES);
		shows = islands.current() != null && (!only.getAsBoolean() || useful(axe, lastHit == null ? null : now.msSince(lastHit), PanelHost.mouseWorks()));
	}

	/** @param sinceHitMs null if I didn't hit a tree yet */
	static boolean useful(boolean axe, Long sinceHitMs, boolean mouseWorks) {
		return axe || mouseWorks || sinceHitMs != null && sinceHitMs < AFTER_HIT_MS;
	}

	boolean shows() {
		return shows;
	}
}
