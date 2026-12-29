package ollie.highblock.features.foraging;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import ollie.highblock.core.Guard;
import ollie.highblock.core.Moment;
import ollie.highblock.core.highlight.HighlightColors;
import ollie.highblock.core.highlight.HighlightConfig;
import ollie.highblock.core.highlight.HighlightLayer;
import ollie.highblock.core.panel.PanelText;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Shows which trees I can leave, and colours the ones that didn't fall after all. */
class DoneMark {
	private static final long TICK_MS = 1_200;
	private static final long PULSE_MS = 600;

	private final HighlightConfig look;
	private final ColorsPage colors;
	private final ForagingConfig.DonePage settings;
	private List<Tree> done = List.of();
	private List<Tree> notDone = List.of();
	private final Map<Tree, Moment> since = new HashMap<>();
	private Moment latest;

	DoneMark(HighlightConfig look, ColorsPage colors, ForagingConfig.DonePage settings) {
		this.look = look;
		this.colors = colors;
		this.settings = settings;
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("highblock", "done"), (graphics, time) -> Guard.run("the done mark", () -> drawTick(graphics)));
	}

	void show(List<Tree> done, List<Tree> notDone) {
		this.done = done;
		this.notDone = notDone;
		since.keySet().retainAll(done);
		for (Tree tree : done) {
			if (since.containsKey(tree)) continue;
			latest = Moment.now();
			since.put(tree, latest);
		}
	}

	/** Whether this tree has a colour of us now, so it shouldn't get its usual one too. */
	boolean marks(Tree tree) {
		return settings.look == DoneLook.TREE && done.contains(tree) || notDone.contains(tree);
	}

	List<Tree> done() {
		return done;
	}

	List<Tree> notDone() {
		return notDone;
	}

	void addTo(List<HighlightLayer> layers, Vec3 camera, int screenHeight) {
		for (Tree tree : done) {
			float strength = settings.look == DoneLook.TREE ? 1 : settings.look == DoneLook.PULSE ? pulse(Moment.now().msSince(since.get(tree))) : 0;
			if (strength > 0) add(layers, tree, colors.done, strength, camera, screenHeight);
		}
		for (Tree tree : notDone) add(layers, tree, colors.notDone, 1, camera, screenHeight);
	}

	private void add(List<HighlightLayer> layers, Tree tree, HighlightColors color, float strength, Vec3 camera, int screenHeight) {
		if (!color.reaches(tree.trunk(), camera)) return;
		var style = look.style(color, screenHeight);
		layers.add(new HighlightLayer(tree, List.of(tree.outerFaces()), strength < 1 ? style.faded(strength) : style));
	}

	/** Up fast, and down slowly. From 0 to 1. */
	static float pulse(long ms) {
		float part = ms / (float) PULSE_MS;
		return part >= 1 ? 0 : part < 0.25f ? Math.max(0.05f, part * 4) : (1 - part) / 0.75f;
	}

	/** Right of the crosshair, where I am looking anyway. */
	private void drawTick(GuiGraphicsExtractor graphics) {
		if (settings.look != DoneLook.TICK || !settings.show || latest == null || Moment.now().msSince(latest) >= TICK_MS) return;
		PanelText.left(graphics, Minecraft.getInstance().font, "\u2714", graphics.guiWidth() / 2 + 8, graphics.guiHeight() / 2 - 4, colors.done.textColor());
	}

	void drawText(LevelRenderContext context, SubmitNodeCollector collector) {
		if (settings.look == DoneLook.TREE) for (Tree tree : done) WorldText.draw(context, collector, tree.trunk(), "Done", colors.done.textColor(), settings.tag);
		for (Tree tree : notDone) WorldText.draw(context, collector, tree.trunk(), "Not done", colors.notDone.textColor(), settings.tag);
	}

	/** For the game test. */
	boolean hasTick() {
		return latest != null && settings.look == DoneLook.TICK;
	}
}
