package io.github.frequin.trailmap.domain.search;

import io.github.frequin.trailmap.domain.Clock;

/** A clock that only moves when told to. */
public final class FakeClock implements Clock {

	private long now;

	@Override
	public long nanoTime() {
		return now;
	}

	public void advance(long nanos) {
		now += nanos;
	}

}
