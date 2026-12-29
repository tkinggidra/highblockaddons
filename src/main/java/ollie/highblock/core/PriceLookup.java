package ollie.highblock.core;

/** One place to look for a price. PriceTable has a list of these, and asks them in order. */
@FunctionalInterface
public interface PriceLookup {
	/** @return null if it doesn't know, and then the next one is asked */
	Price find(String id, PriceSource chosen);
}
