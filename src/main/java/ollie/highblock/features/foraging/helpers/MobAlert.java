package ollie.highblock.features.foraging.helpers;

/** Which mobs from trees I want to be told about. */
public enum MobAlert {
	OFF("Off"), DREADWING("Only Dreadwings"), ALL("All");

	private final String text;

	MobAlert(String text) {
		this.text = text;
	}

	boolean wants(String mob) {
		return this == ALL || this == DREADWING && mob.equals("Dreadwing");
	}

	@Override
	public String toString() {
		return text;
	}
}
