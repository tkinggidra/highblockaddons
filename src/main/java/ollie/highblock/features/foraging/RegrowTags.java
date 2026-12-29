package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import ollie.highblock.core.highlight.HighlightColors;
import ollie.highblock.core.highlight.HighlightConfig;
import ollie.highblock.core.highlight.HighlightLayer;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.Vec3;

/** Draws the regrow timers: a small tag at each trunk. */
class RegrowTags {
	private static final int GREY = 0xD8D8D8;
	private static final int YELLOW = 0xFFE14D;
	private static final int GREEN = 0x6CFF6C;
	private static final int SOON_MS = 5_000;
	private static final int ALMOST_MS = 15_000;
	private static final int EXACT_MS = 10_000;
	/** Closer than this it also says which tree it is. */
	private static final double NEAR = 12;

	private final ForagingConfig.TreesPage settings;
	private final Function<Tree, Double> worth;
	private final HighlightConfig look;
	private final HighlightColors color;
	private List<RegrowTimers.Tag> tags = List.of();
	private RegrowTimers.Tag next;

	/** @param worth what this tree usually gives in coins, or null if we don't know */
	RegrowTags(ForagingConfig.TreesPage settings, Function<Tree, Double> worth, HighlightConfig look, HighlightColors color) {
		this.color = color;
		this.look = look;
		this.settings = settings;
		this.worth = worth;
	}

	/** @param next the best tree to go to, or null */
	void show(List<RegrowTimers.Tag> tags, RegrowTimers.Tag next) {
		this.next = next;
		if (next == null || tags.stream().anyMatch(tag -> tag.key().equals(next.key()))) {
			this.tags = tags;
		} else {
			this.tags = new ArrayList<>(tags);
			this.tags.add(next);
		}
	}

	void drawText(LevelRenderContext context, SubmitNodeCollector collector) {
		if (tags.isEmpty()) return;
		var camera = context.levelState().cameraRenderState;
		// The furthest first, so the closest is on top. Only the next tree goes over all others.
		List<RegrowTimers.Tag> sorted = tags.stream()
				.sorted(Comparator.comparing(this::isNext).thenComparing(Comparator.comparingDouble(
						(RegrowTimers.Tag tag) -> tag.tree().trunk().distanceTo(camera.pos)).reversed())).toList();
		for (RegrowTimers.Tag tag : sorted) {
			Vec3 at = tag.tree().trunk();
			double distance = at.distanceTo(camera.pos);
			String text = text(tag, tag.kind() == RegrowTimers.Kind.READY ? worth.apply(tag.tree()) : null, distance <= NEAR);
			if (isNext(tag)) text = "Next: " + text;
			WorldText.draw(context, collector, at, text, isNext(tag) ? color.textColor() : color(tag), settings.tag, tag.alpha(), 0);
		}
	}

	private boolean isNext(RegrowTimers.Tag tag) {
		return next != null && next.key().equals(tag.key());
	}

	/** The whole tree, so I can also find it between other trees. */
	void addTo(List<HighlightLayer> layers, Vec3 camera, int screenHeight) {
		RegrowTimers.Tag shown = next;
		if (shown == null) return;
		Tree tree = shown.tree();
		if (!color.reaches(tree.trunk(), camera)) return;
		layers.add(new HighlightLayer(tree, List.of(tree.outerFaces()), look.style(color, screenHeight)));
	}

	/** @param worth null if we don't know */
	static String text(RegrowTimers.Tag tag, Double worth, boolean near) {
		String text = switch (tag.kind()) {
			case READY -> worth == null ? "Ready" : TrackerPanel.coins(worth);
			case GONE -> "gone " + tag.ms() / 1000 + "s";
			case GROWING -> {
				if (tag.ms() <= 0) yield "any moment";
				String about = tag.sure() ? "" : "~";
				// Rounded up, so it never says 0 while we still wait.
				yield about + (tag.ms() < EXACT_MS ? String.format(Locale.ROOT, "%.1fs", Math.ceil(tag.ms() / 100.0) / 10) : (tag.ms() + 999) / 1000 + "s");
			}
		};
		return near ? tag.tree().type().sizeName(tag.tree().blocks().size()) + " " + text : text;
	}

	static int color(RegrowTimers.Tag tag) {
		return switch (tag.kind()) {
			case READY -> GREEN;
			case GONE -> GREY;
			case GROWING -> tag.ms() <= SOON_MS ? GREEN : tag.ms() <= ALMOST_MS ? YELLOW : GREY;
		};
	}
}
