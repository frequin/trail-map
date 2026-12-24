package io.github.frequin.trailmap.search;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.DimensionOriginStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

import io.github.frequin.trailmap.TrailMap;
import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.ChunkCoord;
import io.github.frequin.trailmap.domain.search.CandidateSource;
import io.github.frequin.trailmap.domain.search.ChunkSpiralCandidates;
import io.github.frequin.trailmap.domain.search.FixedCandidates;
import io.github.frequin.trailmap.domain.search.Presence;
import io.github.frequin.trailmap.domain.search.RandomSpreadCandidates;
import io.github.frequin.trailmap.domain.search.WorldPort;

/**
 * The structures of a level, for one search. A placement is a {@code structure_set}, the Structure Type of the glossary.
 *
 * <p>Serves its own level only: the {@code dimension} arguments are ignored. Server thread only.
 */
public final class MinecraftWorld implements WorldPort<Holder<StructureSet>> {

	/**
	 * Keeps a chunk loading while a search waits for it. Without {@link TicketType#FLAG_CAN_EXPIRE_IF_UNLOADED}, the
	 * timeout, in ticks, does not run while the chunk is being generated.
	 */
	private static final TicketType TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, TrailMap.id("search"),
			new TicketType(200, TicketType.FLAG_LOADING));

	private final ServerLevel level;
	private final ChunkGeneratorStructureState state;
	private final Registry<Structure> structures;
	private final Map<String, Set<Holder<StructureSet>>> setsByStructure = new HashMap<>();
	private final Map<ChunkPos, CompletableFuture<ChunkResult<ChunkAccess>>> loading = new HashMap<>();

	public MinecraftWorld(ServerLevel level) {
		this.level = level;
		this.state = level.getChunkSource().getGeneratorState();
		this.structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		if (!level.structureManager().shouldGenerateStructures()) {
			return;
		}
		for (Holder<StructureSet> set : state.possibleStructureSets()) {
			for (StructureSet.StructureSelectionEntry entry : set.value().structures()) {
				// No placement: none of the structure's biomes exist in this dimension.
				if (!state.getPlacementsForStructure(entry.structure()).isEmpty()) {
					entry.structure().unwrapKey().ifPresent(key ->
							setsByStructure.computeIfAbsent(key.identifier().toString(), id -> new LinkedHashSet<>()).add(set));
				}
			}
		}
	}

	/** Registers the ticket type (class loading). Call once at mod initialisation. */
	public static void init() {
	}

	@Override
	public List<Holder<StructureSet>> placements(String dimension, String structureId) {
		return List.copyOf(setsByStructure.getOrDefault(structureId, Set.of()));
	}

	@Override
	public CandidateSource candidates(String dimension, Holder<StructureSet> set, BlockXZ origin) {
		StructurePlacement placement = set.value().placement();
		Function<ChunkCoord, BlockXZ> locatePos = chunk -> {
			BlockPos pos = placement.getLocatePos(new ChunkPos(chunk.x(), chunk.z()));
			return new BlockXZ(pos.getX(), pos.getZ());
		};
		return switch (placement) {
			case RandomSpreadStructurePlacement spread -> new RandomSpreadCandidates(origin, spread.spacing(),
					(cellX, cellZ) -> coord(spread.getPotentialStructureChunk(state.getLevelSeed(), cellX * spread.spacing(), cellZ * spread.spacing())), locatePos);
			case ConcentricRingsStructurePlacement rings -> {
				List<ChunkPos> positions = state.getRingPositionsFor(rings);
				yield new FixedCandidates(origin, positions == null ? List.of() : positions.stream().map(MinecraftWorld::coord).toList(), locatePos);
			}
			case DimensionOriginStructurePlacement ignored -> new FixedCandidates(origin, List.of(coord(state.getDimensionOrigin())), locatePos);
			// Placement type of another mod.
			default -> new ChunkSpiralCandidates(origin, locatePos);
		};
	}

	@Override
	public Presence presence(String dimension, String structureId, Holder<StructureSet> set, ChunkCoord chunk) {
		ChunkPos pos = new ChunkPos(chunk.x(), chunk.z());
		Structure structure = structures.getValue(Identifier.parse(structureId));
		CompletableFuture<ChunkResult<ChunkAccess>> load = loading.get(pos);
		if (load == null) {
			StructurePlacement placement = set.value().placement();
			// Rules out most chunks of a placement such as the mineshafts', without reading the disk.
			if (!placement.isStructureChunk(state, chunk.x(), chunk.z())) {
				return Presence.ABSENT;
			}
			return switch (level.structureManager().checkStructurePresence(pos, structure, placement, false)) {
				case START_PRESENT -> Presence.PRESENT;
				case START_NOT_PRESENT -> Presence.ABSENT;
				case CHUNK_LOAD_NEEDED -> {
					loading.put(pos, load(pos));
					yield Presence.PENDING;
				}
			};
		}
		if (!load.isDone()) {
			return Presence.PENDING;
		}
		loading.remove(pos);
		if (load.isCompletedExceptionally()) {
			TrailMap.LOGGER.warn("Chunk {} failed to load during a search, skipping it", pos, load.exceptionNow());
			return Presence.ABSENT;
		}
		ChunkAccess loaded = load.join().orElse(null);
		if (loaded == null) {
			TrailMap.LOGGER.warn("Chunk {} was unloaded during a search, skipping it", pos);
			return Presence.ABSENT;
		}
		StructureStart start = loaded.getStartForStructure(structure);
		return start != null && start.isValid() ? Presence.PRESENT : Presence.ABSENT;
	}

	/** Loads a chunk up to its structure starts, generating it if needed, without blocking the server thread. */
	private CompletableFuture<ChunkResult<ChunkAccess>> load(ChunkPos pos) {
		ServerChunkCache chunks = level.getChunkSource();
		chunks.addTicket(new Ticket(TICKET, ChunkLevel.byStatus(ChunkStatus.STRUCTURE_STARTS)), pos);
		// Called from the server thread, getChunkFuture waits for the chunk; from another thread, it only queues the request.
		return CompletableFuture.supplyAsync(() -> chunks.getChunkFuture(pos.x(), pos.z(), ChunkStatus.STRUCTURE_STARTS, true), Util.backgroundExecutor())
				.thenCompose(Function.identity());
	}

	private static ChunkCoord coord(ChunkPos pos) {
		return new ChunkCoord(pos.x(), pos.z());
	}

}
