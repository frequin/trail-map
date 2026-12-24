package io.github.frequin.trailmap.domain.search;

/** Whether a structure starts at a candidate chunk, as far as the world can tell right now. */
public enum Presence {

	PRESENT,
	ABSENT,
	/** The chunk is loading or being generated in the background: ask again on a later tick. */
	PENDING

}
