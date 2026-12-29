package ollie.highblock.features.foraging;

/** The choices for which wood to show. For a new wood, add it here too. */
public enum Wood {
	ALL(null), FIG(TreeType.FIG), MANGROVE(TreeType.MANGROVE), HELIX(TreeType.HELIX),
	BIRCH(TreeType.BIRCH), SPRUCE(TreeType.SPRUCE), DARK_OAK(TreeType.DARK_OAK), ACACIA(TreeType.ACACIA), JUNGLE(TreeType.JUNGLE);

	private final TreeType type;

	Wood(TreeType type) {
		this.type = type;
	}

	/** Null for all. */
	public TreeType type() {
		return type;
	}

	/** Shown on the panel and the settings screen. */
	@Override
	public String toString() {
		return type == null ? "All" : type.displayName();
	}
}
