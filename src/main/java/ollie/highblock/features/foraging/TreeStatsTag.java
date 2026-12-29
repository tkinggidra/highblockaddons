package ollie.highblock.features.foraging;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import com.google.gson.JsonObject;

import ollie.highblock.core.Island;
import ollie.highblock.core.Moment;
import ollie.highblock.core.highlight.HighlightLayer;
import ollie.highblock.core.highlight.HighlightStyle;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What the tree in front of me gave me so far, and a glow on the trees that gave me a Mango Dye. */
class TreeStatsTag {
	private static final double NEAR = 7;
	private static final int LOOK_EVERY_TICKS = 5;
	/** Prices change, and I may have chopped it again. */
	private static final long KEEP_MS = 5_000;
	private static final int MOST_DROPS = 3;
	private static final double GLOW_RANGE = 128;
	private static final long PULSE_MS = 3_000;
	private static final List<Integer> MANGO = List.of(0xFDBE02, 0xFF7A3D, 0xFF5F8F);

	record Line(String text, int color) {
	}

	private static final int WHITE = 0xFFFFFF;
	private static final int COINS = 0xFFD24A;
	private static final int GREY = 0xD8D8D8;

	private final ForagingConfig.TreesPage settings;
	private final TreeStats stats;
	private final Function<JsonObject, Double> worth;
	private Tree tree;
	private List<Line> lines = List.of();
	private Moment madeAt;
	private List<Tree> golden = List.of();
	private int ticks;

	TreeStatsTag(ForagingConfig.TreesPage settings, TreeStats stats, Function<JsonObject, Double> worth) {
		this.settings = settings;
		this.stats = stats;
		this.worth = worth;
	}

	void onTree(JsonObject line) {
		stats.add(line);
		madeAt = null;
	}

	void tick(Minecraft client, Island island, TreeStore store) {
		if (ticks++ % LOOK_EVERY_TICKS != 0) return;
		boolean here = client.player != null && island != null;
		Moment now = Moment.now();
		Tree before = tree;
		tree = here && settings.stats ? find(client, island, store) : null;
		boolean old = madeAt == null || now.msSince(madeAt) > KEEP_MS;
		if (tree == before && !old) return;
		madeAt = now;
		TreeStats.Stats found = tree == null ? null : stats.of(tree, worth);
		lines = tree == null ? List.of() : lines(tree, found);
		golden = here && settings.dyeGlow ? stats.withDye(store.trees()).stream().filter(one -> one.type().island() == island)
				.sorted(Comparator.comparing(Tree::lowestBlock)).toList() : List.of();
	}

	/** The one I look at, or else the one I stand at. */
	private static Tree find(Minecraft client, Island island, TreeStore store) {
		if (client.hitResult instanceof BlockHitResult at && at.getType() == HitResult.Type.BLOCK) {
			TreeType type = TreeType.of(island, client.level.getBlockState(at.getBlockPos()).getBlock());
			Tree aimed = type == null ? null : store.find(type, at.getBlockPos());
			if (aimed != null) return aimed;
		}
		Vec3 me = client.player.getEyePosition();
		return store.trees().stream().filter(one -> one.type().island() == island && one.trunk().distanceTo(me) <= NEAR)
				.min(Comparator.comparingDouble(one -> one.trunk().distanceTo(me))).orElse(null);
	}

	static List<Line> lines(Tree tree, TreeStats.Stats stats) {
		String name = tree.type().sizeName(tree.blocks().size());
		if (stats == null) return List.of(new Line(name + ", not chopped yet", WHITE));
		List<Line> lines = new ArrayList<>();
		lines.add(new Line(name + ", chopped " + (stats.chops() == 1 ? "once" : String.format(Locale.ROOT, "%,d times", stats.chops())), WHITE));
		if (stats.coins() != null) lines.add(new Line(TrackerPanel.coins(stats.coins()) + " coins", COINS));
		if (stats.chopMs() > 0) lines.add(new Line(TrackerPanel.time(stats.chopMs()) + " of your life", GREY));
		// The last ones first.
		List<String> drops = new ArrayList<>(new LinkedHashSet<>(stats.rare().reversed()));
		for (String drop : drops.subList(0, Math.min(MOST_DROPS, drops.size()))) {
			int times = Collections.frequency(stats.rare(), drop);
			GameItem item = GameItem.fromName(drop);
			lines.add(new Line((times > 1 ? times + "x " : "") + drop, item == null ? WHITE : item.rarity().color()));
		}
		if (drops.size() > MOST_DROPS) lines.add(new Line("and " + (drops.size() - MOST_DROPS) + " other drops", GREY));
		return lines;
	}

	void drawText(LevelRenderContext context, SubmitNodeCollector collector) {
		if (tree == null) return;
		// Below the regrow tag, which is at the same place.
		for (int i = 0; i < lines.size(); i++) WorldText.draw(context, collector, tree.trunk(), lines.get(i).text(), lines.get(i).color(), settings.statsTag, 1, i + 1.5f);
	}

	/** Slowly breathing, in the colours of the dye. */
	void addTo(List<HighlightLayer> layers, Vec3 camera, int screenHeight) {
		List<Tree> near = golden.stream().filter(one -> one.trunk().distanceTo(camera) <= GLOW_RANGE).toList();
		if (near.isEmpty()) return;
		double wave = (1 - Math.cos(System.currentTimeMillis() % PULSE_MS * 2 * Math.PI / PULSE_MS)) / 2;
		int color = GiftFormat.between(MANGO, wave);
		float pixel = screenHeight / 1080f;
		layers.add(new HighlightLayer(near, near.stream().map(Tree::outerFaces).toList(),
				new HighlightStyle(ARGB.color((int) (25 + 25 * wave), color), ARGB.color(230, color), Math.max(1, 3 * pixel), (float) (8 + 14 * wave) * pixel)));
	}

	/** For the game test. */
	List<Line> lines() {
		return lines;
	}

	/** For the game test. */
	List<Tree> golden() {
		return golden;
	}
}
