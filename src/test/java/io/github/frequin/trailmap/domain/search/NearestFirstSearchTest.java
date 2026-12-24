package io.github.frequin.trailmap.domain.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.ChunkCoord;
import io.github.frequin.trailmap.domain.InstanceKey;

class NearestFirstSearchTest {

	private static final String OVERWORLD = "minecraft:overworld";
	private static final long UNLIMITED = Long.MAX_VALUE;

	private static SearchResult runToEnd(NearestFirstSearch<?> search) {
		while (true) {
			var result = search.step(UNLIMITED);
			if (result.isPresent()) {
				return result.get();
			}
		}
	}

	private static NearestFirstSearch<FakeWorld.Placement> search(FakeWorld world, BlockXZ origin, int maxRadius, Set<String> structures) {
		return new NearestFirstSearch<>(world, new SearchRequest(OVERWORLD, origin, structures, maxRadius, key -> false), new FakeClock());
	}

	/** A search 1000 blocks around 0, 0; {@code lootedOrTargeted} may change while it runs. */
	private static NearestFirstSearch<FakeWorld.Placement> search(FakeWorld world, Set<String> structures, Set<InstanceKey> lootedOrTargeted) {
		return new NearestFirstSearch<>(world, new SearchRequest(OVERWORLD, new BlockXZ(0, 0), structures, 1000, lootedOrTargeted::contains), new FakeClock());
	}

	@Test
	void findsTheOnlyInstanceOfAStructure() {
		var villages = new FakeWorld.Placement("villages", 34);
		var world = new FakeWorld().instance("minecraft:village_plains", villages, 10, -5);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("minecraft:village_plains")));

		assertEquals(new SearchResult.Found(new InstanceKey(OVERWORLD, "minecraft:village_plains", new ChunkCoord(10, -5)), new BlockXZ(160, -80)), result);
	}

	@Test
	void findsTheNearestInstanceAcrossPlacementsWithDifferentSpacings() {
		var small = new FakeWorld.Placement("small", 10);
		var large = new FakeWorld.Placement("large", 40);
		var world = new FakeWorld()
				// 400 blocks away, in the third ring of cells of the small placement
				.instance("mod:hut", small, 25, 0)
				// 800 blocks away, in the second ring of cells of the large placement
				.instance("mod:tower", large, 40, 30);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("mod:hut", "mod:tower")));

		assertEquals(new SearchResult.Found(new InstanceKey(OVERWORLD, "mod:hut", new ChunkCoord(25, 0)), new BlockXZ(400, 0)), result);
	}

	@Test
	void prefersTheNearestInstanceOverAnEarlierRingCorner() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				// ring 1, corner cell: about 430 blocks away
				.instance("mod:hut", huts, 19, 19)
				// ring 3, edge cell: 400 blocks away
				.instance("mod:hut", huts, -25, 0);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("mod:hut")));

		assertEquals(new SearchResult.Found(new InstanceKey(OVERWORLD, "mod:hut", new ChunkCoord(-25, 0)), new BlockXZ(-400, 0)), result);
	}

	@Test
	void searchesEveryStructureThatSharesAPlacement() {
		var villages = new FakeWorld.Placement("villages", 34);
		var world = new FakeWorld()
				.instance("minecraft:village_plains", villages, 40, 40)
				.instance("minecraft:village_desert", villages, 5, 3);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("minecraft:village_plains", "minecraft:village_desert")));

		assertEquals(new SearchResult.Found(new InstanceKey(OVERWORLD, "minecraft:village_desert", new ChunkCoord(5, 3)), new BlockXZ(80, 48)), result);
	}

	@Test
	void measuresDistanceFromTheOrigin() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				.instance("mod:hut", huts, 2, 0)
				.instance("mod:hut", huts, 95, 0);

		var result = runToEnd(search(world, new BlockXZ(1500, 0), 1000, Set.of("mod:hut")));

		assertEquals(new SearchResult.Found(new InstanceKey(OVERWORLD, "mod:hut", new ChunkCoord(95, 0)), new BlockXZ(1520, 0)), result);
	}


	@Test
	void ignoresInstancesBeyondTheMaxRadius() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld().instance("mod:hut", huts, 63, 0);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("mod:hut")));

		assertEquals(new SearchResult.NothingFound(OVERWORLD, 1000), result);
	}

	@Test
	void findsAnInstanceExactlyAtTheMaxRadius() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld().instance("mod:hut", huts, 0, 62);

		var result = runToEnd(search(world, new BlockXZ(0, 8), 984, Set.of("mod:hut")));

		assertEquals(new SearchResult.Found(new InstanceKey(OVERWORLD, "mod:hut", new ChunkCoord(0, 62)), new BlockXZ(0, 992)), result);
	}

	@Test
	void findsNothingWhenNoSearchedStructureGeneratesInTheDimension() {
		var result = runToEnd(search(new FakeWorld(), new BlockXZ(0, 0), 1000, Set.of("minecraft:bastion_remnant")));

		assertEquals(new SearchResult.NothingFound(OVERWORLD, 1000), result);
	}

	@Test
	void aLootedOrTargetedStructureIsNeverTheResultAndTheNextOneIs() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				.instance("mod:hut", huts, 5, 0)
				.instance("mod:hut", huts, 15, 0)
				.instance("mod:hut", huts, 45, 0);
		var lootedOrTargeted = Set.of(key("mod:hut", 5, 0), key("mod:hut", 15, 0));

		var result = runToEnd(search(world, Set.of("mod:hut"), lootedOrTargeted));

		assertEquals(new SearchResult.Found(key("mod:hut", 45, 0), new BlockXZ(720, 0)), result);
		// The others cost no chunk loading.
		assertEquals(Set.of(new ChunkCoord(45, 0)), world.testedInstanceChunks());
	}

	@Test
	void findsNothingWhenEveryStructureInRangeIsLootedOrTargeted() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				.instance("mod:hut", huts, 5, 0)
				.instance("mod:hut", huts, 15, 0);

		var result = runToEnd(search(world, Set.of("mod:hut"), Set.of(key("mod:hut", 5, 0), key("mod:hut", 15, 0))));

		assertEquals(new SearchResult.NothingFound(OVERWORLD, 1000), result);
	}

	@Test
	void aLootedStructureDoesNotSetAsideAnotherThatSharesItsStartChunk() {
		var shared = new FakeWorld.Placement("shared", 10);
		var world = new FakeWorld()
				.instance("mod:hut", shared, 25, 0)
				.instance("mod:tower", shared, 25, 0);

		var result = runToEnd(search(world, Set.of("mod:hut", "mod:tower"), Set.of(key("mod:hut", 25, 0))));

		assertEquals(new SearchResult.Found(key("mod:tower", 25, 0), new BlockXZ(400, 0)), result);
	}

	@Test
	void aStructureLootedOrTargetedWhileItsChunkLoadsGivesWayToTheNextOne() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				.instance("mod:hut", huts, 5, 0)
				.instance("mod:hut", huts, 15, 0)
				.loading(1);
		Set<InstanceKey> lootedOrTargeted = new HashSet<>();
		var search = search(world, Set.of("mod:hut"), lootedOrTargeted);

		assertEquals(Optional.empty(), search.step(UNLIMITED));
		assertTrue(search.isWaiting());
		lootedOrTargeted.add(key("mod:hut", 5, 0));

		assertEquals(new SearchResult.Found(key("mod:hut", 15, 0), new BlockXZ(240, 0)), runToEnd(search));
	}

	@Test
	void eachStepStopsOnceItsBudgetIsSpent() {
		var clock = new FakeClock();
		var huts = new FakeWorld.Placement("huts", 2);
		// Every presence test costs 1 ms; the only Instance is far away.
		var world = new FakeWorld(clock, 1_000_000).instance("mod:hut", huts, 50, 0);
		var search = new NearestFirstSearch<>(world, new SearchRequest(OVERWORLD, new BlockXZ(0, 0), Set.of("mod:hut"), 1000, key -> false), clock);

		int steps = 0;
		SearchResult result = null;
		while (result == null) {
			long before = clock.nanoTime();
			result = search.step(3_000_000).orElse(null);
			assertTrue(clock.nanoTime() - before <= 3_000_000, "a step overran its budget");
			steps++;
		}

		assertEquals(new SearchResult.Found(key("mod:hut", 50, 0), new BlockXZ(800, 0)), result);
		assertTrue(steps > 1, "the search should need several steps");
	}

	@Test
	void producingCandidatesCountsInTheBudget() {
		var clock = new FakeClock();
		// 40 structures of 40 placements, whose first batches cost 1 ms each.
		var world = new FakeWorld(clock, 0).batchCost(1_000_000);
		Set<String> structures = new HashSet<>();
		for (int i = 0; i < 40; i++) {
			structures.add("mod:hut_" + i);
			world.placement("mod:hut_" + i, new FakeWorld.Placement("huts_" + i, 100));
		}
		var search = new NearestFirstSearch<>(world, new SearchRequest(OVERWORLD, new BlockXZ(0, 0), structures, 1000, key -> false), clock);

		SearchResult result = null;
		while (result == null) {
			long before = clock.nanoTime();
			result = search.step(3_000_000).orElse(null);
			assertTrue(clock.nanoTime() - before <= 3_000_000, "a step overran its budget");
		}

		assertEquals(new SearchResult.NothingFound(OVERWORLD, 1000), result);
	}

	@Test
	void aStepEndsWithoutWaitingForAChunkThatLoads() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld()
				.instance("mod:hut", huts, 5, 0)
				.instance("mod:hut", huts, 15, 0)
				.loading(2);
		var search = search(world, new BlockXZ(0, 0), 1000, Set.of("mod:hut"));

		assertEquals(Optional.empty(), search.step(UNLIMITED));
		assertTrue(search.isWaiting());
		assertEquals(Optional.empty(), search.step(UNLIMITED));
		assertTrue(search.isWaiting());

		// The nearest one still wins, although its chunk took time to load.
		assertEquals(Optional.of(new SearchResult.Found(key("mod:hut", 5, 0), new BlockXZ(80, 0))), search.step(UNLIMITED));
	}

	@Test
	void aCancelledSearchEndsAsCancelled() {
		var clock = new FakeClock();
		var huts = new FakeWorld.Placement("huts", 2);
		var world = new FakeWorld(clock, 1_000_000).instance("mod:hut", huts, 50, 0);
		var search = new NearestFirstSearch<>(world, new SearchRequest(OVERWORLD, new BlockXZ(0, 0), Set.of("mod:hut"), 1000, key -> false), clock);

		assertEquals(Optional.empty(), search.step(3_000_000));
		search.cancel();

		assertEquals(Optional.of(new SearchResult.Cancelled()), search.step(3_000_000));
	}

	@Test
	void cancellingAnEndedSearchKeepsItsResult() {
		var huts = new FakeWorld.Placement("huts", 10);
		var world = new FakeWorld().instance("mod:hut", huts, 5, 0);
		var search = search(world, new BlockXZ(0, 0), 1000, Set.of("mod:hut"));
		var found = runToEnd(search);

		search.cancel();

		assertEquals(Optional.of(found), search.step(UNLIMITED));
	}

	@Test
	void findsTheNearestInstanceOfAConcentricRingsPlacement() {
		var strongholds = FakeWorld.Placement.rings("strongholds");
		var world = new FakeWorld()
				.decoy(strongholds, 1, 1)
				.instance("minecraft:stronghold", strongholds, 40, 40)
				.instance("minecraft:stronghold", strongholds, -30, 10)
				.instance("minecraft:stronghold", strongholds, 70, 0);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("minecraft:stronghold")));

		assertEquals(new SearchResult.Found(key("minecraft:stronghold", -30, 10), new BlockXZ(-480, 160)), result);
	}

	@Test
	void findsTheNearestInstanceOfAPlacementWithoutAKnownLayout() {
		var odd = FakeWorld.Placement.everyChunk("odd");
		var huts = new FakeWorld.Placement("huts", 34);
		var world = new FakeWorld()
				.instance("mod:odd", odd, 12, -9)
				.instance("mod:odd", odd, 3, 20)
				.instance("mod:hut", huts, 30, 30);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 1000, Set.of("mod:odd", "mod:hut")));

		assertEquals(new SearchResult.Found(key("mod:odd", 12, -9), new BlockXZ(192, -144)), result);
	}

	@Test
	void findsNothingInAnEmptyPlacementWithoutAKnownLayout() {
		var odd = FakeWorld.Placement.everyChunk("odd");
		var world = new FakeWorld().placement("mod:odd", odd);

		var result = runToEnd(search(world, new BlockXZ(0, 0), 200, Set.of("mod:odd")));

		assertEquals(new SearchResult.NothingFound(OVERWORLD, 200), result);
	}

	private static InstanceKey key(String structureId, int chunkX, int chunkZ) {
		return new InstanceKey(OVERWORLD, structureId, new ChunkCoord(chunkX, chunkZ));
	}

}
