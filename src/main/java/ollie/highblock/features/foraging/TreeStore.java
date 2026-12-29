package ollie.highblock.features.foraging;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import ollie.highblock.core.BrokenFile;
import ollie.highblock.core.Island;
import ollie.highblock.core.ModLog;

import net.minecraft.core.BlockPos;

/**
 * All trees we know: the ones that come with the mod, and on top of those the ones I logged myself. Only my own are in
 * trees.json. That file is island, then tree type, then a list of trees.
 * Each tree maps a block id to the positions that have it:
 * <pre>{"moonglade marsh": {"fig": [{"stripped_spruce_wood": [[x,y,z], ...]}], "mangrove": []}, ...}</pre>
 */
public class TreeStore {
	public enum Result { NEW, UPDATED, ALREADY_KNOWN, TOO_SMALL }

	private final Path file;
	/** My own. */
	private final List<Tree> logged = new ArrayList<>();
	private final Set<Tree> builtIn;
	/** Both together, with every tree only once. */
	private List<Tree> trees = List.of();
	/** Saved before there was a minimum. Nothing uses them, but they stay in the file. */
	private final List<Tree> loosePieces = new ArrayList<>();

	private TreeStore(Path file, List<Tree> builtIn) {
		this.file = file;
		this.builtIn = new LinkedHashSet<>(builtIn);
	}

	public List<Tree> trees() {
		return trees;
	}

	/** Whether this one came with the mod. Its tree may be gone or changed by now. */
	public boolean isBuiltIn(Tree tree) {
		return builtIn.contains(tree);
	}

	/** My own trees win: if one has logs that the built-in tree doesn't have, Hypixel changed that tree. */
	private void combine() {
		List<Tree> all = new ArrayList<>(logged);
		for (Tree tree : builtIn) {
			List<Tree> same = logged.stream().filter(mine -> mine.type() == tree.type() && overlaps(mine, tree.blocks().keySet())).toList();
			if (!same.stream().allMatch(mine -> has(tree, mine.blocks().keySet()))) continue;
			all.removeAll(same);
			all.add(tree);
		}
		trees = List.copyOf(all);
	}

	private static boolean overlaps(Tree tree, Set<BlockPos> blocks) {
		return !Collections.disjoint(tree.blocks().keySet(), blocks);
	}

	private static boolean has(Tree tree, Set<BlockPos> blocks) {
		return tree.blocks().keySet().containsAll(blocks);
	}

	/** In blocks, or 0 if I know no tree of this type. */
	public double averageSize(TreeType type) {
		return trees.stream().filter(tree -> tree.type() == type).mapToInt(tree -> tree.blocks().size()).average().orElse(0);
	}

	/** The stored tree that has this block, or null. */
	public Tree find(TreeType type, BlockPos pos) {
		for (Tree tree : trees) {
			if (tree.type() == type && tree.blocks().containsKey(pos)) return tree;
		}
		return null;
	}

	/**
	 * Whether this is too small to be a tree, and not the last part of a tree I know. Hypixel left some branches that
	 * don't touch their tree, such as one of 5 logs. The smallest real trees I know have 98 (fig), 87 (mangrove) and 45
	 * logs (helix).
	 */
	public boolean isLoosePiece(TreeType type, Set<BlockPos> scanned) {
		return scanned.size() < type.leastBlocks() && scanned.stream().allMatch(pos -> find(type, pos) == null);
	}

	/**
	 * Adds a tree, or updates the entry it already has. Trees never touch each other, so sharing even one
	 * position with a stored tree means it is the same tree. Blocks are only ever added to an entry, so
	 * scanning a half-chopped tree can't shrink it, and a tree first seen half-chopped fills in later.
	 * If almost nothing was left of a new tree, it is saved the next time.
	 */
	public Result add(TreeType type, Map<BlockPos, String> scanned) {
		if (isLoosePiece(type, scanned.keySet())) return Result.TOO_SMALL;

		// Nothing new about a tree that came with the mod, so it doesn't have to go in my file.
		if (builtIn.stream().anyMatch(tree -> tree.type() == type && has(tree, scanned.keySet()) && trees.contains(tree))) return Result.ALREADY_KNOWN;

		List<Tree> sameTree = logged.stream().filter(tree -> tree.type() == type && overlaps(tree, scanned.keySet())).toList();

		Map<BlockPos, String> merged = new HashMap<>();
		sameTree.forEach(tree -> merged.putAll(tree.blocks()));
		merged.putAll(scanned);

		// Usually one match. Two or more happens when pieces of one tree were logged separately before.
		if (sameTree.size() == 1 && sameTree.getFirst().blocks().equals(merged)) return Result.ALREADY_KNOWN;

		logged.removeAll(sameTree);
		logged.add(new Tree(type, merged));
		// It was the last part of a tree after all.
		loosePieces.removeIf(piece -> piece.type() == type && merged.keySet().containsAll(piece.blocks().keySet()));
		combine();
		save();
		return sameTree.isEmpty() ? Result.NEW : Result.UPDATED;
	}

	/** @param builtIn the trees that come with the mod */
	public static TreeStore load(Path file, List<Tree> builtIn) {
		TreeStore store = new TreeStore(file, builtIn);
		if (Files.exists(file)) store.readFile();
		store.combine();
		return store;
	}

	private void readFile() {
		try (Reader reader = Files.newBufferedReader(file)) {
			JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
			for (Island island : Island.values()) {
				if (!root.has(island.key())) continue;
				for (Tree tree : fromJson(island, root.getAsJsonObject(island.key()))) {
					(tree.blocks().size() < tree.type().leastBlocks() ? loosePieces : logged).add(tree);
				}
			}
		} catch (IOException | RuntimeException e) {
			// Not half of it: then nobody would notice that trees are missing.
			logged.clear();
			loosePieces.clear();
			BrokenFile.keep(file, e);
			return;
		}
		ModLog.LOGGER.info("Loaded {} trees from {}", logged.size(), file);
	}

	/** @param woods for each wood of this island, a list of trees */
	static List<Tree> fromJson(Island island, JsonObject woods) {
		List<Tree> trees = new ArrayList<>();
		for (TreeType type : TreeType.values()) {
			if (type.island() != island || !woods.has(type.key())) continue;
			for (JsonElement tree : woods.getAsJsonArray(type.key())) trees.add(new Tree(type, blocksFromJson(tree.getAsJsonObject())));
		}
		return trees;
	}

	private void save() {
		try {
			Files.createDirectories(file.getParent());
			// Write a second file and swap it in, so a crash mid-write can't damage the real one.
			Path temp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(temp, toJson());
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			ModLog.LOGGER.error("Could not save {}", file, e);
		}
	}

	/** Gson's own pretty printing puts every number on its own line, so the layout here is by hand: one tree per line. */
	private String toJson() {
		List<String> islands = new ArrayList<>();
		for (Island island : Island.values()) {
			List<String> types = new ArrayList<>();
			for (TreeType type : TreeType.values()) {
				if (type.island() != island) continue;
				List<String> lines = Stream.concat(logged.stream(), loosePieces.stream())
						.filter(tree -> tree.type() == type)
						.map(tree -> "\n\t\t\t" + blocksToJson(tree.blocks()))
						.toList();
				types.add("\n\t\t\"" + type.key() + "\": [" + String.join(",", lines) + (lines.isEmpty() ? "]" : "\n\t\t]"));
			}
			islands.add("\n\t\"" + island.key() + "\": {" + String.join(",", types) + "\n\t}");
		}
		return "{" + String.join(",", islands) + "\n}\n";
	}

	private static JsonObject blocksToJson(Map<BlockPos, String> blocks) {
		// Sorted, so saving the same tree always gives the same text.
		Map<String, JsonArray> byId = new TreeMap<>();
		blocks.keySet().stream().sorted(Comparator.<BlockPos>naturalOrder()).forEach(pos -> {
			JsonArray xyz = new JsonArray();
			xyz.add(pos.getX());
			xyz.add(pos.getY());
			xyz.add(pos.getZ());
			byId.computeIfAbsent(blocks.get(pos), id -> new JsonArray()).add(xyz);
		});

		JsonObject json = new JsonObject();
		byId.forEach(json::add);
		return json;
	}

	private static Map<BlockPos, String> blocksFromJson(JsonObject json) {
		Map<BlockPos, String> blocks = new HashMap<>();
		for (String id : json.keySet()) {
			for (JsonElement element : json.getAsJsonArray(id)) {
				JsonArray xyz = element.getAsJsonArray();
				blocks.put(new BlockPos(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt()), id);
			}
		}
		return blocks;
	}
}
