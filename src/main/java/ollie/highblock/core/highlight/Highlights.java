package ollie.highblock.core.highlight;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.IntFunction;

import ollie.highblock.core.Guard;
import ollie.highblock.core.ModLog;
import ollie.highblock.core.pictures.Pictures;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.phys.Vec3;

/**
 * Draws everything that features want to highlight, in one style. Normally as a flat tint with one outline around it
 * (FlatHighlights). With a shader pack that would get lost, so then it is drawn as part of the world (SimpleHighlights).
 */
public class Highlights {
	/** Something that has blocks to highlight. */
	public interface Source {
		/** Called every frame. Add a layer for each highlight, or nothing. */
		void addTo(List<HighlightLayer> layers, Vec3 camera, int screenHeight);
	}

	/** Something that writes in the world. */
	public interface Text {
		void draw(LevelRenderContext context, SubmitNodeCollector collector);
	}

	private final HighlightConfig config;
	private final List<Source> sources = new ArrayList<>();
	private final List<Text> texts = new ArrayList<>();
	private final List<IntFunction<GuideLine>> lines = new ArrayList<>();
	private final FlatHighlights flat = new FlatHighlights();
	private List<HighlightLayer> layers = List.of();
	private Pictures pictures;
	private boolean broken;
	private boolean onlySimple;
	private double lastMs;

	public Highlights(HighlightConfig config) {
		this.config = config;
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> Guard.run("collecting highlights", () -> collect(context)));
		LevelRenderEvents.AFTER_SOLID_FEATURES.register(context -> {
			if (!isSimple() && !layers.isEmpty()) Guard.run("looking through water", flat::keepSolidDepth);
		});
		LevelRenderEvents.END_MAIN.register(this::finish);
	}

	/** What is added later is drawn on top. */
	public void add(Source source) {
		sources.add(source);
	}

	/** Text is always on top of the highlights. */
	public void addText(Text text) {
		texts.add(text);
	}

	/** @param line gets the height of the screen. Null when there is nothing to point at */
	public void addLine(IntFunction<GuideLine> line) {
		lines.add(line);
	}

	private List<GuideLine> lines() {
		int height = Minecraft.getInstance().gameRenderer.mainRenderTarget().height;
		return lines.stream().map(line -> line.apply(height)).filter(Objects::nonNull).toList();
	}

	/** Where a highlight finds a picture of mine. */
	public void setPictures(Pictures pictures) {
		this.pictures = pictures;
	}

	public HighlightConfig config() {
		return config;
	}

	private boolean isSimple() {
		return broken || onlySimple || ShaderPacks.isOn();
	}

	private void collect(LevelRenderContext context) {
		long start = System.nanoTime();
		List<HighlightLayer> now = new ArrayList<>();
		int height = Minecraft.getInstance().gameRenderer.mainRenderTarget().height;
		sources.forEach(source -> Guard.run("a highlight", () -> source.addTo(now, context.levelState().cameraRenderState.pos, height)));
		now.forEach(layer -> drawPicture(context, layer));
		now.removeIf(layer -> !layer.style().isVisible());
		layers = now;
		if (isSimple()) {
			SimpleHighlights.draw(context, layers);
			lines().forEach(line -> line.drawInWorld(context));
			texts.forEach(text -> text.draw(context, context.submitNodeCollector()));
		}
		lastMs = (System.nanoTime() - start) / 1e6;
	}

	/** This is part of the world, so it is already there when the tint and the outline go over it. */
	private void drawPicture(LevelRenderContext context, HighlightLayer layer) {
		String name = layer.style().picture();
		if (name.isBlank()) return;
		List<BlockFace> faces = layer.shapes().stream().flatMap(List::stream).toList();
		Surface.Moving moving = Surface.Moving.find(name);
		String picture = moving != null || pictures == null ? null : pictures.find(name);
		if (moving != null) Surface.draw(context, faces, moving);
		else if (picture != null) Surface.draw(context, faces, pictures.onSheet(picture), layer.style().opacity());
	}

	/** After the world is drawn: we need to know what is in front of our blocks. */
	private void finish(LevelRenderContext context) {
		if (isSimple()) return;
		long start = System.nanoTime();
		try {
			flat.draw(layers, context.levelState().cameraRenderState.pos, config.smoothReach(Minecraft.getInstance().gameRenderer.mainRenderTarget().height));
			lines().forEach(line -> flat.drawLine(line, context.levelState().cameraRenderState.pos));
			flat.drawTexts(collector -> texts.forEach(text -> text.draw(context, collector)));
		} catch (RuntimeException e) {
			broken = true;
			ModLog.LOGGER.error("Could not draw the highlights, so from now on they are simpler", e);
		}
		lastMs += (System.nanoTime() - start) / 1e6;
	}

	/** For the game test. */
	public boolean isBroken() {
		return broken;
	}

	/** For the game test: as if a shader pack was on. */
	public void onlySimple(boolean simple) {
		onlySimple = simple;
	}

	/** For the game test: the time the last frame took us, without the graphics card's own work. */
	public double lastMs() {
		return lastMs;
	}
}
