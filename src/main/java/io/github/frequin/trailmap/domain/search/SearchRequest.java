package io.github.frequin.trailmap.domain.search;

import java.util.Set;

import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.InstanceKey;

/**
 * What to search for.
 *
 * @param dimension      the dimension searched
 * @param origin         where the player stood when the search started
 * @param structureIds   the searchable Structures
 * @param maxRadius      horizontal radius in blocks; farther Instances are ignored
 * @param candidateTypes number of nearest Structure Types the Destination is drawn from, at least 1
 * @param visited        Instances set aside because they are Visited
 * @param skipped        Instances set aside because they are Skipped
 */
public record SearchRequest(String dimension, BlockXZ origin, Set<String> structureIds, int maxRadius, int candidateTypes, Set<InstanceKey> visited, Set<InstanceKey> skipped) {

	public SearchRequest {
		if (candidateTypes < 1) {
			throw new IllegalArgumentException("candidateTypes must be positive: " + candidateTypes);
		}
		structureIds = Set.copyOf(structureIds);
		visited = Set.copyOf(visited);
		skipped = Set.copyOf(skipped);
	}

}
