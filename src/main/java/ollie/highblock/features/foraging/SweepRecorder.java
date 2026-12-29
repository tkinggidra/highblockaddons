package ollie.highblock.features.foraging;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import ollie.highblock.core.ModLog;
import ollie.highblock.core.Moment;

import net.minecraft.core.BlockPos;

/**
 * Writes down what each hit does to a tree, to find out later how Sweep really works. One line per event in sweeps.jsonl:
 * <pre>
 * seen   a tree when I first hit it, with the logs that were already missing
 * hit    I started hitting a block
 * done   the Done signal turned green, and "not_done" if the tree didn't fall in time
 * sweep  Hypixel's Sweep Details, and "penalty" for each line that came with it
 * gone   logs that vanished, with how many are left
 * back   logs that came back
 * gift   the Tree Gift
 * </pre>
 * Nothing is matched here: two hits can be 0.1 seconds apart, so that is better done later, with all data at hand.
 * It never writes who did something.
 */
class SweepRecorder implements TreeWatcher.Listener {
	private static final long FLUSH_MS = 5_000;
	/** A tree I hit stays interesting until it is back. */
	private static final long FOLLOW_MS = 10 * 60_000;

	private final Path file;
	private final long mostBytes;
	private final BooleanSupplier on;
	private final Executor writer;
	private final Map<BlockPos, Moment> followed = new HashMap<>();
	private final StringBuilder waiting = new StringBuilder();
	private Moment lastFlush;
	private SweepDetails sweep;
	private int penaltiesSaved;

	/**
	 * @param mostBytes for sweeps.jsonl and the older sweeps.old.jsonl together
	 * @param writer    runs the slow part, writing to disk, outside of the game's own thread
	 */
	SweepRecorder(Path file, long mostBytes, BooleanSupplier on, Executor writer) {
		this.file = file;
		this.mostBytes = mostBytes;
		this.on = on;
		this.writer = writer;
	}

	/** @param tree the known tree this block is part of, or null for a new one */
	void onHit(TreeWatcher.Watched tree, TreeType type, BlockPos pos, Moment now) {
		if (!on.getAsBoolean()) return;
		if (tree != null && followed.put(tree.key(), now) == null) seen(tree, now);
		JsonObject line = line("hit", now);
		line.addProperty("tree_type", type.key());
		line.add("block", position(pos));
		add(line);
	}

	/** @param stage what the Done signal says about this tree from now on */
	void onStage(TreeWatcher.Watched tree, DoneSignal.Stage stage, Moment now) {
		if (!on.getAsBoolean()) return;
		JsonObject line = line(stage == DoneSignal.Stage.DONE ? "done" : "not_done", now);
		line.add("tree", position(tree.key()));
		line.addProperty("left", tree.left());
		add(line);
	}

	void onSweep(SweepDetails details) {
		if (!on.getAsBoolean()) return;
		savePenalties();
		sweep = details;
		penaltiesSaved = 0;
		JsonObject line = line("sweep", details.at());
		line.addProperty("tree_name", details.treeName());
		line.addProperty("sweep", details.sweep());
		line.addProperty("toughness", details.toughness());
		line.addProperty("logs", details.logs());
		add(line);
	}

	void onGift(TreeGift gift) {
		if (!on.getAsBoolean()) return;
		JsonObject line = line("gift", gift.at());
		line.addProperty("tree_name", gift.treeName());
		line.addProperty("cut_percent", gift.cutPercent());
		add(line);
	}

	@Override
	public void onSeen(TreeWatcher.Watched tree, Moment now) {
		if (on.getAsBoolean() && followed.containsKey(tree.key())) seen(tree, now);
	}

	@Override
	public void onChanged(TreeWatcher.Watched tree, int before, List<BlockPos> gone, List<BlockPos> back, Moment now) {
		if (!on.getAsBoolean() || !followed.containsKey(tree.key())) return;
		if (!gone.isEmpty()) add(change("gone", tree, before, gone, now));
		if (!back.isEmpty()) add(change("back", tree, before, back, now));
	}

	/** Call every tick. */
	void tick(Moment now) {
		savePenalties();
		followed.values().removeIf(hit -> now.msSince(hit) > FOLLOW_MS);
		if (lastFlush == null) lastFlush = now;
		if (now.msSince(lastFlush) >= FLUSH_MS) {
			lastFlush = now;
			flush();
		}
	}

	/** For another world. */
	void clear() {
		followed.clear();
		sweep = null;
		flush();
	}

	/** Penalty lines arrive just after the sweep they belong to. */
	private void savePenalties() {
		if (sweep == null) return;
		for (; penaltiesSaved < sweep.penalties().size(); penaltiesSaved++) {
			SweepDetails.Penalty penalty = sweep.penalties().get(penaltiesSaved);
			JsonObject line = line("penalty", sweep.at());
			line.addProperty("name", penalty.name());
			line.addProperty("percent", penalty.percent());
			line.addProperty("logs", penalty.logs());
			line.addProperty("text", penalty.text());
			add(line);
		}
	}

	private void seen(TreeWatcher.Watched tree, Moment now) {
		JsonObject line = line("seen", now);
		line.addProperty("tree_type", tree.tree().type().key());
		line.add("tree", position(tree.key()));
		line.addProperty("tree_size", tree.size());
		line.addProperty("left", tree.left());
		line.add("missing", positions(tree.missing()));
		add(line);
	}

	private static JsonObject change(String event, TreeWatcher.Watched tree, int before, List<BlockPos> blocks, Moment now) {
		JsonObject line = line(event, now);
		line.add("tree", position(tree.key()));
		line.addProperty("before", before);
		line.addProperty("left", tree.left());
		line.add("blocks", positions(blocks));
		return line;
	}

	private static JsonObject line(String event, Moment at) {
		JsonObject line = new JsonObject();
		line.addProperty("event", event);
		line.addProperty("at_ms", at.epochMs());
		return line;
	}

	private static JsonArray position(BlockPos pos) {
		JsonArray xyz = new JsonArray();
		xyz.add(pos.getX());
		xyz.add(pos.getY());
		xyz.add(pos.getZ());
		return xyz;
	}

	private static JsonArray positions(List<BlockPos> blocks) {
		JsonArray all = new JsonArray();
		blocks.forEach(pos -> all.add(position(pos)));
		return all;
	}

	private void add(JsonObject line) {
		waiting.append(line).append('\n');
	}

	void flush() {
		if (waiting.isEmpty()) return;
		byte[] bytes = waiting.toString().getBytes(StandardCharsets.UTF_8);
		waiting.setLength(0);
		writer.execute(() -> write(bytes));
	}

	/** When the file is half of the limit it becomes the old one, and the old one before it goes. */
	private void write(byte[] bytes) {
		try {
			Files.createDirectories(file.getParent());
			if (Files.exists(file) && Files.size(file) + bytes.length > mostBytes / 2) {
				Files.move(file, file.resolveSibling("sweeps.old.jsonl"), StandardCopyOption.REPLACE_EXISTING);
			}
			Files.write(file, bytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.error("Could not add to {}", file, e);
		}
	}
}
