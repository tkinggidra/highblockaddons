package ollie.highblock.core;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;

/** Answers "am I on SkyBlock, and on which island?" by reading the sidebar title and the tab list once a second. */
public class IslandDetector {
	private static final int CHECK_EVERY_TICKS = 20;
	/** The tab list takes a moment to fill after joining. */
	private static final int SURE_AFTER_CHECKS = 20;

	private Island current;
	private boolean skyblock;
	private int ticks;
	/** Checks in a row on SkyBlock without a word about the island. */
	private int withoutArea;

	/** The island I'm on, or null when it isn't one we log. */
	public Island current() {
		return current;
	}

	/** Also on islands that we don't log. */
	public boolean onSkyblock() {
		return skyblock;
	}

	/** On SkyBlock, but the tab list doesn't say where. You can switch that line off in Hypixel's settings. */
	public boolean isAreaMissing() {
		return withoutArea >= SURE_AFTER_CHECKS;
	}

	public void tick(Minecraft client) {
		if (client.level == null) {
			current = null;
			skyblock = false;
			withoutArea = 0;
			return;
		}
		if (ticks++ % CHECK_EVERY_TICKS != 0) return;

		skyblock = isOnSkyblock(client);
		List<String> lines = skyblock ? TabList.lines(client) : List.of();
		withoutArea = skyblock && !Island.saysArea(lines) ? withoutArea + 1 : 0;
		Island detected = Island.fromTabList(lines);
		if (detected != current) {
			ModLog.LOGGER.info("Island: {}", detected == null ? "not a logged island" : detected.key());
			current = detected;
		}
	}

	/** The sidebar's title says SKYBLOCK in every SkyBlock lobby. */
	private static boolean isOnSkyblock(Minecraft client) {
		Objective sidebar = client.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
		return sidebar != null && ChatText.plain(sidebar.getDisplayName()).contains("SKYBLOCK");
	}
}
