package ollie.highblock.features.foraging.helpers;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Works out how the Moonglade Beacon has to be tuned. In the upper row a pane of the right colour walks at the right
 * speed, with a note of the right pitch. The lower row is mine. I still do all the clicking.
 */
class BeaconTuner {
	/** One tick of the menu. A colour is null when there is no pane in that row. */
	record Look(String color, int place, int myPlace, String myColor, String mySpeed, String myPitch) {
	}

	private record Note(int tick, float pitch) {
	}

	static final Pattern COLOR = Pattern.compile("Current color: ([\\w ]+)");
	static final Pattern SPEED = Pattern.compile("Current speed: (\\d+)");
	static final Pattern PITCH = Pattern.compile("Current pitch: (\\w+)");
	private static final int KEEP = 5;
	private static final int LEAST_STEPS = 3;

	private int tick;
	private Look last;
	private int movedAt = -100;
	private int mineMovedAt = -100;
	private final Deque<Integer> steps = new ArrayDeque<>();
	private final List<Note> notes = new ArrayList<>();
	private String pitch;

	void look(Look now) {
		tick++;
		if (last != null && now.color() != null && last.color() != null && now.place() != last.place()) {
			if (movedAt > 0) steps.add(tick - movedAt);
			if (steps.size() > KEEP) steps.remove();
			movedAt = tick;
		}
		if (last != null && now.myPlace() != last.myPlace()) mineMovedAt = tick;
		last = now;
		// Two ticks later we know which row moved with it. If both did, it could be either.
		notes.removeIf(note -> {
			if (tick - note.tick() < 2) return false;
			boolean theirs = Math.abs(movedAt - note.tick()) <= 1, mine = Math.abs(mineMovedAt - note.tick()) <= 1;
			if (theirs && !mine) pitch = name(note.pitch());
			return true;
		});
	}

	void onNote(float notePitch) {
		notes.add(new Note(tick, notePitch));
	}

	static String name(float pitch) {
		return pitch < 0.45f ? "Low" : pitch < 1.15f ? "Normal" : "High";
	}

	/** Null until we have seen enough steps. */
	String speed() {
		if (steps.size() < LEAST_STEPS) return null;
		int middle = steps.stream().sorted().toList().get(steps.size() / 2);
		return String.valueOf(Math.clamp(6 - middle / 10, 1, 5));
	}

	List<String> lines() {
		if (last == null) return List.of();
		return List.of(line("Colour", last.myColor(), last.color()), line("Speed", last.mySpeed(), speed()), line("Pitch", last.myPitch(), pitch));
	}

	private static String line(String what, String mine, String wanted) {
		if (wanted == null) return what + ": listening...";
		if (wanted.equalsIgnoreCase(mine)) return what + ": OK";
		return what + ": make it " + wanted.toUpperCase(Locale.ROOT) + (mine == null ? "" : " (now " + mine + ")");
	}

	/** The first group in the first line that fits, or null. */
	static String find(Pattern pattern, List<String> lines) {
		for (String line : lines) {
			Matcher found = pattern.matcher(line.strip());
			if (found.matches()) return found.group(1);
		}
		return null;
	}
}
