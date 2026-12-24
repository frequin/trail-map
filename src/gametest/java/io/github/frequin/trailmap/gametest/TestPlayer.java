package io.github.frequin.trailmap.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import io.github.frequin.trailmap.domain.BlockXZ;
import io.github.frequin.trailmap.domain.ChunkCoord;
import io.github.frequin.trailmap.item.ModItems;

/** A server player without connection that records the action bar messages it receives. */
class TestPlayer extends ServerPlayer {

	/** Distance between the players of two tests, more than twice the search radius. */
	private static final int SITE_SPACING = 10_000;
	private static int sites;

	final List<Component> overlayMessages = new ArrayList<>();

	private TestPlayer(GameTestHelper helper) {
		super(helper.getLevel().getServer(), helper.getLevel(), new GameProfile(UUID.randomUUID(), "test-map-player"), ClientInformation.createDefault());
		GameType.SURVIVAL.updatePlayerAbilities(getAbilities());
	}

	/** A player far from those of the other tests: the world remembers the structures their maps lead to. */
	static TestPlayer holdingTrailMap(GameTestHelper helper) {
		return holdingTrailMap(helper, new Vec3(0.5, 64, ++sites * SITE_SPACING + 0.5));
	}

	static TestPlayer holdingTrailMap(GameTestHelper helper, Vec3 pos) {
		TestPlayer player = new TestPlayer(helper);
		player.setPos(pos.x, pos.y, pos.z);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.TRAIL_MAP));
		return player;
	}

	InteractionResult useHeldItem() {
		return gameMode.useItem(this, level(), getMainHandItem(), InteractionHand.MAIN_HAND);
	}

	/** The chunk this many chunks east of the player. */
	ChunkCoord chunkEast(int chunks) {
		ChunkCoord own = ChunkCoord.containing(new BlockXZ(blockPosition().getX(), blockPosition().getZ()));
		return new ChunkCoord(own.x() + chunks, own.z());
	}

	/** How many of an item the whole inventory holds, hands included. */
	int count(Item item) {
		int count = 0;
		for (ItemStack stack : getInventory()) {
			count += stack.is(item) ? stack.getCount() : 0;
		}
		return count;
	}

	@Override
	public GameType gameMode() {
		return GameType.SURVIVAL;
	}

	@Override
	public boolean isClientAuthoritative() {
		return false;
	}

	@Override
	public void sendOverlayMessage(Component message) {
		overlayMessages.add(message);
	}

}
