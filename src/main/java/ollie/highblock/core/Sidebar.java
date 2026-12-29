package ollie.highblock.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/** Reads the lines on the right of the screen, from top to bottom. */
public final class Sidebar {
	private Sidebar() {
	}

	public static List<String> lines(Minecraft client) {
		List<String> lines = new ArrayList<>();
		if (client.level == null) return lines;
		Scoreboard board = client.level.getScoreboard();
		Objective sidebar = board.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (sidebar == null) return lines;
		board.listPlayerScores(sidebar).stream().sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed())
				.forEach(entry -> lines.add(text(board.getPlayersTeam(entry.owner()), entry).strip()));
		return lines;
	}

	/** Hypixel writes a line in the two parts of a team, around a name that means nothing. */
	private static String text(PlayerTeam team, PlayerScoreEntry entry) {
		String parts = team == null ? "" : ChatText.plain(team.getPlayerPrefix()) + ChatText.plain(team.getPlayerSuffix());
		Component own = entry.display() == null ? entry.ownerName() : entry.display();
		return parts.isBlank() ? ChatText.plain(own) : parts;
	}
}
