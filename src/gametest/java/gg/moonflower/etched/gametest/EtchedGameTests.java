package gg.moonflower.etched.gametest;

import java.lang.reflect.Method;
import java.util.ArrayList;

import net.fabricmc.fabric.api.gametest.v1.CustomTestMethodInvoker;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.ai.behavior.VillagerGoalPackages;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import org.spongepowered.asm.mixin.MixinEnvironment;

import gg.moonflower.etched.common.blockentity.AlbumJukeboxBlockEntity;
import gg.moonflower.etched.common.blockentity.RadioBlockEntity;
import gg.moonflower.etched.common.block.RadioBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import gg.moonflower.etched.common.entity.MinecartJukebox;
import gg.moonflower.etched.common.item.MinecartJukeboxItem;
import gg.moonflower.etched.core.registry.EtchedBlocks;
import gg.moonflower.etched.core.registry.EtchedEntities;
import gg.moonflower.etched.core.registry.EtchedItems;
import gg.moonflower.etched.core.registry.EtchedVillagers;

public final class EtchedGameTests implements CustomTestMethodInvoker {
	@GameTest
	public void blockDropsRespectExplosionSurvival(GameTestHelper helper) {
		var states = java.util.List.of(
				EtchedBlocks.ETCHING_TABLE.get().defaultBlockState(),
				EtchedBlocks.ALBUM_JUKEBOX.get().defaultBlockState(),
				EtchedBlocks.RADIO.get().defaultBlockState(),
				EtchedBlocks.RADIO.get().defaultBlockState().setValue(RadioBlock.PORTAL, true));
		for (var state : states) {
			var params = new LootParams.Builder(helper.getLevel())
					.withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(helper.absolutePos(new BlockPos(1, 1, 1))))
					.withParameter(LootContextParams.TOOL, ItemStack.EMPTY)
					.withParameter(LootContextParams.EXPLOSION_RADIUS, Float.MAX_VALUE);
			boolean suppressed = false;
			for (int attempt = 0; attempt < 16; attempt++) {
				suppressed |= state.getDrops(params).isEmpty();
			}
			helper.assertTrue(suppressed, "Explosion survival condition was ignored for " + state);
		}
		helper.succeed();
	}

	@GameTest
	public void radioDropsMatchPortalState(GameTestHelper helper) {
		for (boolean portal : new boolean[]{false, true}) {
			var state = EtchedBlocks.RADIO.get().defaultBlockState().setValue(RadioBlock.PORTAL, portal);
			var drops = Block.getDrops(state, helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), null, null, ItemStack.EMPTY);
			var expected = portal ? EtchedBlocks.PORTAL_RADIO_ITEM.get() : EtchedBlocks.RADIO.get().asItem();
			helper.assertTrue(drops.size() == 1 && drops.getFirst().is(expected) && drops.getFirst().getCount() == 1,
					"Radio with portal=" + portal + " must drop exactly its own item; got " + drops);
		}
		helper.succeed();
	}

	@GameTest
	public void auditServerMixins(GameTestHelper helper) {
		MixinEnvironment.getCurrentEnvironment().audit();
		helper.succeed();
	}

	@GameTest
	public void vanillaVillagerLoadsAndTicks(GameTestHelper helper) {
		Villager villager = helper.spawn(EntityTypes.VILLAGER, 1, 1, 1);
		helper.runAfterDelay(5, () -> {
			helper.assertEntityPresent(EntityTypes.VILLAGER);
			if (!villager.isAlive()) {
				throw helper.assertionException("Villager was removed while its AI was ticking");
			}
			helper.succeed();
		});
	}

	@GameTest(maxTicks = 160)
	public void villagerPopulationSurvivesExtendedAiTicks(GameTestHelper helper) {
		var villagers = new ArrayList<Villager>(32);
		for (int index = 0; index < 32; index++) {
			villagers.add(helper.spawn(EntityTypes.VILLAGER, 1 + index % 8, 1, 1 + index / 8));
		}
		helper.runAfterDelay(100, () -> {
			long survivors = villagers.stream().filter(Villager::isAlive).count();
			helper.assertTrue(survivors == villagers.size(),
					"Expected all 32 villagers to survive 100 AI ticks, but only " + survivors + " remained");
			helper.succeed();
		});
	}

	@GameTest
	public void bardWorkPackageBuildsSuccessfully(GameTestHelper helper) {
		var bardKey = ResourceKey.create(Registries.VILLAGER_PROFESSION, EtchedVillagers.BARD.getId());
		var bard = helper.getLevel().registryAccess()
				.lookupOrThrow(Registries.VILLAGER_PROFESSION)
				.getOrThrow(bardKey);
		var workPackage = VillagerGoalPackages.getWorkPackage(bard, 0.5F);
		helper.assertTrue(!workPackage.isEmpty(), "Bard work package was empty");
		helper.succeed();
	}

	@GameTest
	public void etchedBlocksLoadWithExpectedBlockEntities(GameTestHelper helper) {
		helper.setBlock(1, 1, 1, EtchedBlocks.ETCHING_TABLE.get());
		helper.setBlock(2, 1, 1, EtchedBlocks.ALBUM_JUKEBOX.get());
		helper.setBlock(3, 1, 1, EtchedBlocks.RADIO.get());
		helper.assertBlockPresent(EtchedBlocks.ETCHING_TABLE.get(), 1, 1, 1);
		helper.assertBlockPresent(EtchedBlocks.ALBUM_JUKEBOX.get(), 2, 1, 1);
		helper.assertBlockPresent(EtchedBlocks.RADIO.get(), 3, 1, 1);
		helper.getBlockEntity(new BlockPos(2, 1, 1), AlbumJukeboxBlockEntity.class);
		helper.getBlockEntity(new BlockPos(3, 1, 1), RadioBlockEntity.class);
		helper.succeed();
	}

	@GameTest
	public void jukeboxMinecartSpawnsAndTicks(GameTestHelper helper) {
		MinecartJukebox minecart = helper.spawn(EtchedEntities.JUKEBOX_MINECART.get(), 1, 1, 1);
		helper.runAfterDelay(5, () -> {
			helper.assertTrue(minecart.isAlive(), "Etched jukebox minecart did not survive its first ticks");
			helper.assertEntityPresent(EtchedEntities.JUKEBOX_MINECART.get());
		helper.succeed();
		});
	}

	@GameTest
	public void dispenserPlacesJukeboxMinecartOnRail(GameTestHelper helper) {
		// Minecraft 26.4 resolves dispenser behavior from the data-driven dispense_behavior component.
		var stack = new ItemStack(EtchedItems.JUKEBOX_MINECART.get());
		var behavior = stack.get(DataComponents.DISPENSE_BEHAVIOR);
		helper.assertTrue(behavior != null && behavior.is(MinecartJukeboxItem.DISPENSE_BEHAVIOR),
				"Jukebox minecart must use etched:jukebox_minecart dispense behavior; got " + behavior);

		this.loadDispenser(helper, stack);
		helper.setBlock(2, 0, 1, Blocks.STONE);
		helper.setBlock(2, 1, 1, Blocks.RAIL);
		helper.pulseRedstone(new BlockPos(0, 1, 1), 2);
		helper.succeedWhen(() -> {
			helper.assertEntityPresent(EtchedEntities.JUKEBOX_MINECART.get(), 2, 1, 1);
			helper.assertTrue(helper.getBlockEntity(new BlockPos(1, 1, 1), DispenserBlockEntity.class).isEmpty(),
					"Dispenser should consume the placed jukebox minecart");
		});
	}

	@GameTest
	public void dispenserDropsJukeboxMinecartWithoutRail(GameTestHelper helper) {
		this.loadDispenser(helper, new ItemStack(EtchedItems.JUKEBOX_MINECART.get()));
		helper.setBlock(2, 0, 1, Blocks.STONE);
		helper.pulseRedstone(new BlockPos(0, 1, 1), 2);
		helper.succeedWhen(() -> {
			helper.assertItemEntityPresent(EtchedItems.JUKEBOX_MINECART.get());
			helper.assertEntityNotPresent(EtchedEntities.JUKEBOX_MINECART.get());
		});
	}

	private void loadDispenser(GameTestHelper helper, ItemStack stack) {
		helper.setBlock(1, 1, 1, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
		helper.getBlockEntity(new BlockPos(1, 1, 1), DispenserBlockEntity.class).setItem(0, stack);
	}

	@Override
	public void invokeTestMethod(GameTestHelper helper, Method method) throws ReflectiveOperationException {
		helper.setBlock(0, 0, 0, Blocks.AIR);
		method.invoke(this, helper);
	}
}
