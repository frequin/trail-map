package io.github.frequin.trailmap;

import java.util.function.Supplier;

/**
 * Test seam: a production value that a test replaces for the duration of an action, then restores. Used where the
 * gametest world does not offer what production reads (structures, for example).
 */
public final class Seam<T> {

	private T current;

	public Seam(T production) {
		this.current = production;
	}

	public T get() {
		return current;
	}

	/** Replaces the value for the duration of {@code action}, then restores the previous one, even on exception. */
	public <R> R with(T replacement, Supplier<R> action) {
		T previous = current;
		current = replacement;
		try {
			return action.get();
		} finally {
			current = previous;
		}
	}
}
