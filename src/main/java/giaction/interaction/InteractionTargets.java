package giaction.interaction;

import giaction.artifact.table.ReturningTable;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;

import java.util.List;

public final class InteractionTargets {
    private InteractionTargets() {}

    public static AABB area(Player player) {
        BlockPos center = player.blockPosition();
        return new AABB(center.offset(-2, -3, -2), center.offset(3, 4, 3));
    }

    public static boolean contains(Player player, BlockPos pos) {
        AABB area = area(player);
        return area.contains(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    public static boolean block(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        var block = state.getBlock();
        return block instanceof ReturningTable || block instanceof EnderChestBlock
                || block instanceof BedBlock || block instanceof FenceGateBlock
                || block instanceof BellBlock || block instanceof CakeBlock || block instanceof CandleCakeBlock
                || block instanceof CandleBlock && state.getValue(CandleBlock.LIT)
                || block instanceof ComposterBlock && state.getValue(ComposterBlock.LEVEL) == ComposterBlock.MAX_LEVEL
                || block instanceof JukeboxBlock && state.getValue(JukeboxBlock.HAS_RECORD)
                || block instanceof FlowerPotBlock pot && pot.getContent() != Blocks.AIR
                || block instanceof LeverBlock || block instanceof NoteBlock || block instanceof RepeaterBlock
                || block instanceof ComparatorBlock || block instanceof ButtonBlock || state.is(BlockTags.SIGNS)
                || block instanceof DoorBlock door && door.type().canOpenByHand()
                || state.is(BlockTags.WOODEN_TRAPDOORS) && block instanceof TrapDoorBlock
                || state.getMenuProvider(level, pos) != null;
    }

    public static boolean entity(Player player, Entity entity) {
        if (entity == player || !entity.isAlive() || entity.isSpectator() || entity == player.getVehicle()
                || !area(player).intersects(entity.getBoundingBox())
                || !player.level().getWorldBorder().isWithinBounds(entity.blockPosition())) {
            return false;
        }
        if (entity instanceof TamableAnimal animal) {
            return animal.isOwnedBy(player);
        }
        if (entity instanceof AbstractHorse horse) {
            return !horse.isBaby();
        }
        return entity instanceof AbstractVillager || entity instanceof MenuProvider || entity instanceof ContainerEntity
                || entity instanceof Boat || entity instanceof Minecart
                || entity instanceof Saddleable saddleable && saddleable.isSaddled();
    }

    public static List<BlockPos> parts(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos otherPos = pos.relative(ChestBlock.getConnectedDirection(state));
            if (level.hasChunkAt(otherPos)) {
                BlockState other = level.getBlockState(otherPos);
                if (other.is(state.getBlock()) && other.getValue(ChestBlock.FACING) == state.getValue(ChestBlock.FACING)
                        && other.getValue(ChestBlock.TYPE) == state.getValue(ChestBlock.TYPE).getOpposite()) {
                    return List.of(pos, otherPos);
                }
            }
        } else if (state.getBlock() instanceof DoorBlock) {
            boolean upper = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER;
            BlockPos otherPos = upper ? pos.below() : pos.above();
            BlockState other = level.getBlockState(otherPos);
            if (other.is(state.getBlock()) && other.getValue(DoorBlock.HALF) != state.getValue(DoorBlock.HALF)) {
                return List.of(pos, otherPos);
            }
        } else if (state.getBlock() instanceof BedBlock) {
            var facing = state.getValue(BedBlock.FACING);
            var part = state.getValue(BedBlock.PART);
            BlockPos otherPos = pos.relative(part == BedPart.FOOT ? facing : facing.getOpposite());
            if (level.hasChunkAt(otherPos)) {
                BlockState other = level.getBlockState(otherPos);
                if (other.is(state.getBlock()) && other.getValue(BedBlock.FACING) == facing
                        && other.getValue(BedBlock.PART) != part) {
                    return List.of(pos, otherPos);
                }
            }
        }
        return List.of(pos);
    }
}
