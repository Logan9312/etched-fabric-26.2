package gg.moonflower.etched.common.item;

import com.mojang.serialization.MapCodec;
import gg.moonflower.etched.common.entity.MinecartJukebox;
import gg.moonflower.etched.core.Etched;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DispenseBehavior;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * @author Ocelot
 */
public class MinecartJukeboxItem extends Item {

    /**
     * Dispenser behavior list used by the jukebox minecart. Minecraft 26.4 resolves dispenser behavior
     * from the item's data-driven {@code dispense_behavior} component; the list itself is defined in
     * {@code data/etched/dispense_behavior/jukebox_minecart.json} as this placement followed by
     * {@code minecraft:drop_item}, matching the previous fall-back-to-default-dispense behavior.
     */
    public static final ResourceKey<List<DispenseBehavior>> DISPENSE_BEHAVIOR = ResourceKey.create(Registries.DISPENSE_BEHAVIOR, Etched.etchedPath("jukebox_minecart"));

    public MinecartJukeboxItem(Item.Properties properties) {
        super(properties);
    }

    /**
     * Places a jukebox minecart in front of a dispenser, or fails so the next behavior (dropping the item) runs.
     */
    public static final class PlaceJukeboxMinecartBehavior implements DispenseBehavior {

        public static final PlaceJukeboxMinecartBehavior INSTANCE = new PlaceJukeboxMinecartBehavior();
        public static final MapCodec<PlaceJukeboxMinecartBehavior> MAP_CODEC = MapCodec.unit(INSTANCE);

        private PlaceJukeboxMinecartBehavior() {
        }

        @Override
        public DispenseResult execute(BlockSource source, ItemStack stack) {
            Direction direction = source.state().getValue(DispenserBlock.FACING);
            ServerLevel serverlevel = source.level();
            Vec3 vec3 = source.center();
            double d0 = vec3.x() + (double) direction.getStepX() * 1.125;
            double d1 = Math.floor(vec3.y()) + (double) direction.getStepY();
            double d2 = vec3.z() + (double) direction.getStepZ() * 1.125;
            BlockPos blockpos = source.pos().relative(direction);
            BlockState blockstate = serverlevel.getBlockState(blockpos);
            RailShape railshape = blockstate.getBlock() instanceof BaseRailBlock railBlock
                    ? blockstate.getValue(railBlock.getShapeProperty())
                    : RailShape.NORTH_SOUTH;
            double d3;
            if (blockstate.is(BlockTags.RAILS)) {
                if (railshape.isSlope()) {
                    d3 = 0.6;
                } else {
                    d3 = 0.1;
                }
            } else {
                if (!blockstate.isAir() || !serverlevel.getBlockState(blockpos.below()).is(BlockTags.RAILS)) {
                    return DispenseResult.failure();
                }

                BlockState blockstate1 = serverlevel.getBlockState(blockpos.below());
                RailShape railshape1 = blockstate1.getBlock() instanceof BaseRailBlock railBlock
                        ? blockstate1.getValue(railBlock.getShapeProperty())
                        : RailShape.NORTH_SOUTH;
                if (direction != Direction.DOWN && railshape1.isSlope()) {
                    d3 = -0.4;
                } else {
                    d3 = -0.9;
                }
            }

            MinecartJukebox jukeboxMinecart = new MinecartJukebox(serverlevel, d0, d1 + d3, d2);
            serverlevel.addFreshEntity(jukeboxMinecart);
            stack.shrink(1);
            return DispenseResult.success(stack);
        }

        @Override
        public MapCodec<PlaceJukeboxMinecartBehavior> codec() {
            return MAP_CODEC;
        }
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState blockstate = level.getBlockState(pos);
        if (!blockstate.is(BlockTags.RAILS)) {
            return InteractionResult.FAIL;
        }

        ItemStack itemstack = context.getItemInHand();
        if (level instanceof ServerLevel serverlevel) {
            RailShape railshape = blockstate.getBlock() instanceof BaseRailBlock railBlock
                    ? blockstate.getValue(railBlock.getShapeProperty())
                    : RailShape.NORTH_SOUTH;
            double d0 = 0.0;
            if (railshape.isSlope()) {
                d0 = 0.5;
            }

            MinecartJukebox jukeboxMinecart = new MinecartJukebox(level, pos.getX() + 0.5D, pos.getY() + 0.0625D + d0, pos.getZ() + 0.5D);
            serverlevel.addFreshEntity(jukeboxMinecart);
            serverlevel.gameEvent(GameEvent.ENTITY_PLACE, pos, GameEvent.Context.of(context.getPlayer(), serverlevel.getBlockState(pos.below())));
        }

        itemstack.shrink(1);
        return InteractionResult.SUCCESS;
    }
}
