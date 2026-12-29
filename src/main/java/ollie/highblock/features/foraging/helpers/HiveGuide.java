package ollie.highblock.features.foraging.helpers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ollie.highblock.core.Island;
import ollie.highblock.core.ModChat;
import ollie.highblock.core.ModLog;
import ollie.highblock.core.highlight.BlockFace;
import ollie.highblock.core.highlight.GuideLine;
import ollie.highblock.core.highlight.HighlightConfig;
import ollie.highblock.core.highlight.HighlightLayer;
import ollie.highblock.features.foraging.WorldText;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Leads me past the honeyhives that are ready when I ask for it, and remembers per profile when I emptied which. */
class HiveGuide {
	private static final String LOOTED = "You stick your hand into the honeyhive and feel around...";
	private static final String QUEEN_BEE = "QUEEN BEE! The Honeyhive instantly refilled with loot!";
	private static final int LOOK_EVERY_TICKS = 10;
	/** Further than this between two looks: I warped. */
	private static final double WARP_DISTANCE = 60;
	private static final int YELLOW = 0xFFD23C;
	/** From my last look at a hive until chat says that I looted it. */
	private static final long LOOKED_MS = 2_000;

	private final HelpersConfig config;
	private final HighlightConfig look;
	private final Path file;
	private final Supplier<String> profile;
	private final BlockFinder nests = new BlockFinder(state -> state.is(Blocks.BEE_NEST));
	private final Set<BlockPos> reported = new HashSet<>();
	private JsonObject saved;
	private String current;
	private Honeyhives hives = new Honeyhives();
	private boolean here;
	private boolean guiding;
	private int target = -1;
	private BlockPos lastMe;
	private int ticks;
	private BlockPos lookedAt;
	private long lookedMs;
	private Object shapeOf;
	private List<List<BlockFace>> shape = List.of();

	HiveGuide(HelpersConfig config, HighlightConfig look, Path file, Supplier<String> profile) {
		this.config = config;
		this.look = look;
		this.file = file;
		this.profile = profile;
		saved = read(file);
	}

	/**
	 * @param island where I am, or null
	 * @param aim    the block I look at, or null
	 */
	void tick(Level level, Island island, BlockPos me, BlockPos aim) {
		long now = System.currentTimeMillis();
		if (level != null && aim != null && level.getBlockState(aim).is(Blocks.BEE_NEST)) {
			lookedAt = aim.immutable();
			lookedMs = now;
		}
		changeProfile(now);
		boolean wasHere = here;
		here = level != null && island == Island.TORRHUS_CANYON;
		if (!here) guiding = false;
		if (here && !wasHere) hives.forgetTarget();
		if (here) nests.tick(level, me);
		else nests.clear();
		if (ticks++ % LOOK_EVERY_TICKS != 0) return;
		if (here) look(level, now);
		if (here && lastMe != null && !lastMe.closerThan(me, WARP_DISTANCE)) hives.forgetTarget();
		lastMe = me;
		target = here ? hives.next(me, now) : -1;
		if (hives.allJustBack(now)) allBack();
		save();
	}

	private void changeProfile(long now) {
		String name = profile.get();
		if (name == null || name.equals(current)) return; // Until we know it, nothing is saved.
		current = name;
		hives = Honeyhives.load(saved.has(name) && saved.get(name).isJsonObject() ? saved.getAsJsonObject(name) : null, now);
	}

	private void look(Level level, long now) {
		List<BlockPos> found = new ArrayList<>();
		// A fence above it: that nest hangs in a tree that is protected, and it is no honeyhive.
		for (BlockPos nest : nests.all().keySet()) if (!level.getBlockState(nest.above()).is(Blocks.BIRCH_FENCE)) found.add(nest);
		List<Integer> inView = new ArrayList<>();
		List<BlockPos> listed = hives.listed();
		for (int i = 0; i < listed.size(); i++) if (hasLookedAround(listed.get(i))) inView.add(i);
		for (BlockPos unknown : hives.place(found, inView)) {
			// Not near one that we just can't see all around yet.
			if (listed.stream().noneMatch(one -> one.closerThan(unknown, 5)) && reported.add(unknown)) ModLog.LOGGER.info("A bee nest that isn't in the list of honeyhives: {}", unknown.toShortString());
		}
		List<BlockPos> blocks = hives.blocks();
		for (int i : inView) {
			if (blocks.get(i) == null) {
				if (reported.add(listed.get(i))) ModLog.LOGGER.info("No honeyhive near {}", listed.get(i).toShortString());
				continue;
			}
			BlockState state = level.getBlockState(blocks.get(i));
			if (!state.is(Blocks.BEE_NEST)) continue;
			boolean full = state.getValue(BeehiveBlock.HONEY_LEVEL) == BeehiveBlock.MAX_HONEY_LEVELS;
			hives.onSeen(i, full ? Honeyhives.Seen.READY : Honeyhives.Seen.EMPTY, now);
		}
	}

	/** Its nest may stand in the chunk next to it. */
	private boolean hasLookedAround(BlockPos pos) {
		return nests.hasLookedAt(pos.offset(4, 0, 4)) && nests.hasLookedAt(pos.offset(-4, 0, 4))
				&& nests.hasLookedAt(pos.offset(4, 0, -4)) && nests.hasLookedAt(pos.offset(-4, 0, -4));
	}

	void onMessage(String line, BlockPos me) {
		if (!here) return;
		long now = System.currentTimeMillis();
		// Two hives can stand right next to each other, so the one I look at says more than where I stand.
		if (line.equals(LOOTED)) hives.onLooted(lookedAt != null && now - lookedMs <= LOOKED_MS ? lookedAt : me, now);
		if (line.equals(QUEEN_BEE)) {
			hives.onQueenBee();
			if (config.queenBee) Alert.show("Queen Bee! Hive is full again", YELLOW, Alert.HIVE);
		}
	}

	void allBack() {
		config.hiveSound.play();
		if (config.hiveSound.on) ModChat.show(ModChat.line("All honeyhives are ready again."));
	}

	/** The key. Returns what to tell me. */
	String toggle() {
		if (!here) return "Honeyhives are in Torrhus Canyon. Press this again there";
		guiding = !guiding;
		if (!guiding) return "Honeyhive guide off";
		hives.forgetTarget(); // Start at the closest one.
		long now = System.currentTimeMillis();
		if (hives.ready(now) > 0 || hives.existing() == 0) return "Honeyhive guide on";
		int soonest = hives.soonest(now);
		return "No honeyhive is ready yet, the next one in " + text(hives.waitMs(soonest, now), hives.isAbout(soonest));
	}

	/** @param atMost we only know the longest it can take */
	static String text(long ms, boolean atMost) {
		long seconds = (ms + 999) / 1000;
		return (atMost ? "< " : "") + (seconds >= 60 ? (seconds + 59) / 60 + "m" : seconds + "s");
	}

	/** The hive to go to, or null if the guide is off. */
	private BlockPos shown() {
		return target < 0 || !guiding || !here ? null : hives.blocks().get(target);
	}

	/** An outline around the hive itself: with two next to each other, a text above them doesn't say which one. */
	void addTo(List<HighlightLayer> layers, Vec3 camera, int screenHeight) {
		BlockPos hive = shown();
		if (hive == null || !config.hiveLook.reaches(Vec3.atCenterOf(hive), camera)) return;
		if (!hive.equals(shapeOf)) shape = List.of(BlockFace.outside(Set.of(hive)));
		shapeOf = hive;
		layers.add(new HighlightLayer(hive, shape, look.style(config.hiveLook, screenHeight).seenThroughWalls()));
	}

	/** From my crosshair to the hive, or null. */
	GuideLine line(int screenHeight) {
		BlockPos hive = shown();
		if (hive == null || !config.hiveLine) return null;
		return new GuideLine(Vec3.atCenterOf(hive), 0xFF000000 | config.hiveLook.textColor(), Math.max(1, look.style(config.hiveLook, screenHeight).width()));
	}

	/** Only the one to go to: Hypixel has its own timers above the hives. */
	void drawText(LevelRenderContext context, SubmitNodeCollector collector) {
		BlockPos hive = shown();
		if (hive == null) return;
		String text = "Next hive (" + hives.ready(System.currentTimeMillis()) + "/" + hives.existing() + " ready)";
		// Just above Hypixel's own text.
		WorldText.draw(context, collector, Vec3.atCenterOf(hive).add(0, 1.6, 0), text, config.hiveLook.textColor(), config.hiveTag, 1, -0.5f);
	}

	private static JsonObject read(Path file) {
		if (!Files.exists(file)) return new JsonObject();
		try {
			return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
		} catch (IOException | RuntimeException e) {
			ModLog.LOGGER.warn("Could not read {}", file, e);
			return new JsonObject();
		}
	}

	private void save() {
		if (current == null) return;
		JsonObject now = hives.save();
		if (now.equals(saved.get(current)) || !saved.has(current) && now.getAsJsonArray("waiting").isEmpty()) return;
		saved.add(current, now);
		try {
			Files.createDirectories(file.getParent());
			Path fresh = file.resolveSibling(file.getFileName() + ".new");
			Files.writeString(fresh, saved.toString());
			Files.move(fresh, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			ModLog.LOGGER.error("Could not save {}", file, e);
		}
	}

	/** For the game test. */
	BlockPos target() {
		return target < 0 ? null : hives.blocks().get(target);
	}
}
