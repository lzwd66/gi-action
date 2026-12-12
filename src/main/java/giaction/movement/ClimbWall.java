package giaction.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Predicate;

public final class ClimbWall {
    private static final double ENTRY_DOT = Math.cos(Math.toRadians(5));
    private static final double CORNER_DOT = Math.sin(Math.toRadians(5));
    // Reach the supporting face after moving off a ladder's 3/16-block projection.
    private static final double GRAB_MARGIN = 0.23;
    private static final double MANTLE_REACH = 2;
    private static final double CLEARANCE = 0.002;
    private static final double[] LATERAL_SAMPLES = {0, -0.64, 0.64};

    private ClimbWall() {}

    static Direction entry(Player player, Vec3 input, Predicate<ResourceLocation> excluded) {
        if (input.lengthSqr() < 1.0e-6) {
            return null;
        }
        Direction primary = Direction.getNearest(input.x, 0, input.z);
        if (contact(player, primary, id -> false) == null) {
            return null;
        }

        Direction side = primary.getClockWise();
        double lateral = dot(input, side);
        if (lateral < 0) {
            side = side.getOpposite();
        }
        boolean towardCorner = Math.abs(lateral) > input.length() * CORNER_DOT
                && contact(player, side, id -> false) != null;
        if (!towardCorner && dot(input, primary) / input.length() < ENTRY_DOT) {
            return null;
        }
        double jumpHeight = jumpHeight(player);
        if (grabbable(player, primary, excluded, jumpHeight)) {
            return primary;
        }
        return towardCorner && grabbable(player, side, excluded, jumpHeight) ? side : null;
    }

    private static double dot(Vec3 input, Direction face) {
        return input.x * face.getStepX() + input.z * face.getStepZ();
    }

    private static double jumpHeight(Player player) {
        var boost = player.getEffect(MobEffects.JUMP);
        double jumpVelocity = 0.42F + (boost == null ? 0 : 0.1F * (boost.getAmplifier() + 1));
        double jumpHeight = 0;
        while (jumpVelocity > 0 && player.getY() + jumpHeight < player.level().getMaxBuildHeight()) {
            jumpHeight += jumpVelocity;
            jumpVelocity = (jumpVelocity - 0.08) * 0.98;
        }
        return jumpHeight;
    }

    private static boolean grabbable(Player player, Direction face, Predicate<ResourceLocation> excluded,
                                     double jumpHeight) {
        if (onLadder(player, face, excluded)) {
            return true;
        }
        if (contact(player, face, excluded) == null) {
            return false;
        }
        for (double height = 0.15; height < jumpHeight + 0.02; height += 0.25) {
            if (wallAt(player, face, height, id -> false) == null) {
                return false;
            }
        }
        return wallAt(player, face, jumpHeight + 0.02, id -> false) != null;
    }

    static Corner corner(Player player, Direction wall, int strafe, Predicate<ResourceLocation> excluded) {
        if (strafe == 0) {
            return null;
        }
        Direction lateral = strafe > 0 ? wall.getCounterClockWise() : wall.getClockWise();
        if (contact(player, lateral, excluded) != null) {
            return new Corner(lateral, null);
        }

        Direction nextWall = lateral.getOpposite();
        Vec3 towardWall = Vec3.atLowerCornerOf(wall.getNormal());
        Vec3 alongEdge = Vec3.atLowerCornerOf(lateral.getNormal());
        double width = player.getBbWidth();
        Vec3 position = player.position();
        if (contact(player, wall, position.add(alongEdge.scale(width)), excluded) != null) {
            return null;
        }

        // Clear the old edge, then reach far enough around it for the new wall to face the center of the player.
        var box = player.getBoundingBox().deflate(1.0e-5);
        double searchDistance = width + GRAB_MARGIN;
        for (double distance = 0.04; distance <= searchDistance; distance += 0.04) {
            Vec3 outward = alongEdge.scale(distance);
            if (!player.level().noCollision(player, box.expandTowards(outward))) {
                break;
            }
            var aroundBox = box.move(outward);
            for (double depth = 0.12; depth <= searchDistance; depth += 0.06) {
                Vec3 around = towardWall.scale(depth);
                if (!player.level().noCollision(player, aroundBox.expandTowards(around))) {
                    break;
                }
                Vec3 target = position.add(outward).add(around);
                for (double height = 0.18; height < player.getBbHeight(); height += 0.30) {
                    var hit = wallAt(player, nextWall, target, height, excluded);
                    if (hit == null) {
                        continue;
                    }
                    double gap = dot(hit.getLocation().subtract(target), nextWall) - width / 2 - CLEARANCE;
                    Vec3 grip = alongEdge.scale(-Math.max(0, gap));
                    if (player.level().noCollision(player, aroundBox.move(around).expandTowards(grip))) {
                        return new Corner(nextWall, target.add(grip));
                    }
                }
            }
        }
        return null;
    }

    public static boolean holdForCorner(Player player, Direction wall, int strafe, Vec3 step,
                                        Predicate<ResourceLocation> excluded) {
        return strafe != 0 && contact(player, wall, player.position().add(step.x, 0, step.z), excluded) == null
                && corner(player, wall, strafe, excluded) != null;
    }

    record Corner(Direction face, Vec3 position) {}

    static BlockHitResult contact(Player player, Direction wall, Predicate<ResourceLocation> excluded) {
        return contact(player, wall, player.position(), excluded);
    }

    public static boolean onLadder(Player player, Direction wall, Predicate<ResourceLocation> excluded) {
        return wall != null && contact(player, wall, player.position(), excluded, true) != null;
    }

    private static BlockHitResult contact(Player player, Direction wall, Vec3 position,
                                          Predicate<ResourceLocation> excluded) {
        return contact(player, wall, position, excluded, false);
    }

    private static BlockHitResult contact(Player player, Direction wall, Vec3 position,
                                          Predicate<ResourceLocation> excluded, boolean ladderOnly) {
        // Sample through the body to cover slabs and walls made from a mixture of block types.
        Vec3 sideways = Vec3.atLowerCornerOf(wall.getClockWise().getNormal());
        double top = player.getBbHeight() - 0.04;
        int segments = Math.max(1, Mth.ceil(top / 0.24));
        for (int sample = 0; sample <= segments; sample++) {
            double height = Mth.lerp(sample / (double) segments, 0.04, top);
            for (double side : LATERAL_SAMPLES) {
                Vec3 origin = position.add(sideways.scale(side * player.getBbWidth() / 2));
                var hit = wallAt(player, wall, origin, height, excluded);
                if (hit != null && (!ladderOnly || player.level().getBlockState(hit.getBlockPos()).getBlock() instanceof LadderBlock)) {
                    return hit;
                }
            }
        }
        return null;
    }

    static ActionMotion.Mantle mantle(Player player, Direction wall, BlockHitResult contact,
                                      Predicate<ResourceLocation> excluded) {
        Vec3 inward = Vec3.atLowerCornerOf(wall.getNormal());
        Vec3 across = contact == null
                ? player.position().add(inward.scale(player.getBbWidth() + 0.06))
                : contact.getLocation().add(inward.scale(player.getBbWidth() / 2 + 0.06));
        // A climb jump can cross the lip between two server ticks and lose the last horizontal contact.
        double low = contact == null ? 0.65 : 0.04;
        BlockHitResult top = player.level().clip(new ClipContext(
                new Vec3(across.x, player.getY() + MANTLE_REACH + 0.02, across.z),
                new Vec3(across.x, player.getY() - low, across.z),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (top.getType() == HitResult.Type.MISS || top.isInside() || top.getDirection() != Direction.UP) {
            return null;
        }
        double rise = top.getLocation().y - player.getY();
        if (rise > MANTLE_REACH + 1.0e-5 || contact == null && (rise > 0
                || excluded.test(BuiltInRegistries.BLOCK.getKey(player.level().getBlockState(top.getBlockPos()).getBlock())))) {
            return null;
        }
        Vec3 target = top.getLocation().add(0, CLEARANCE, 0);
        Vec3 lift = new Vec3(0, Math.max(0, target.y - player.getY()), 0);
        Vec3 acrossLedge = new Vec3(target.x - player.getX(), 0, target.z - player.getZ());
        var box = player.getBoundingBox().deflate(1.0e-5);
        if (!player.level().noCollision(player, box.expandTowards(lift))
                || !player.level().noCollision(player, box.move(lift).expandTowards(acrossLedge))
                || !player.level().noCollision(player, box.move(target.subtract(player.position())))) {
            return null;
        }
        return new ActionMotion.Mantle(player.position(), target);
    }

    private static BlockHitResult wallAt(Player player, Direction wall, double height,
                                         Predicate<ResourceLocation> excluded) {
        return wallAt(player, wall, player.position(), height, excluded);
    }

    private static BlockHitResult wallAt(Player player, Direction wall, Vec3 origin, double height,
                                         Predicate<ResourceLocation> excluded) {
        Vec3 from = origin.add(0, height, 0);
        double reach = player.getBbWidth() / 2 + GRAB_MARGIN;
        Vec3 to = from.add(wall.getStepX() * reach, 0, wall.getStepZ() * reach);
        BlockHitResult hit = player.level().clip(new ClipContext(from, to,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player) {
            @Override
            public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
                if (state.getBlock() instanceof LadderBlock && state.getValue(LadderBlock.FACING) == wall.getOpposite()) {
                    return state.getShape(level, pos);
                }
                return super.getBlockShape(state, level, pos);
            }
        });
        if (hit.getType() == HitResult.Type.MISS) {
            return null;
        }
        var state = player.level().getBlockState(hit.getBlockPos());
        boolean ladder = state.getBlock() instanceof LadderBlock && state.getValue(LadderBlock.FACING) == wall.getOpposite();
        if (!ladder && (hit.isInside() || hit.getDirection() != wall.getOpposite())) {
            return null;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return excluded.test(id) ? null : hit;
    }
}
