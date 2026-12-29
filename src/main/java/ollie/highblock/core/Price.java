package ollie.highblock.core;

/**
 * What one item is worth.
 *
 * @param asking nobody has paid this yet: it is only what the cheapest seller asks
 */
public record Price(double coins, boolean asking) {
}
