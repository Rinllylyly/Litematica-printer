package com.rinllylyly.litematicaprinter.print;

import com.rinllylyly.litematicaprinter.mixin.BlockItemAccessor;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.SlabType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Finds how to click so that vanilla places exactly the state in the schematic.
 * Instead of hard-coding rules per block, it tries clicks and look angles and asks the item what it would place.
 */
public final class PlacementPlanner {
    /** Properties that are decided at the moment of placing. Others (shape, power, ...) follow from neighbors. */
    private static final List<Property<?>> ORIENTATION = List.of(
        Properties.FACING,
        Properties.HORIZONTAL_FACING,
        Properties.HOPPER_FACING,
        Properties.AXIS,
        Properties.HORIZONTAL_AXIS,
        Properties.SLAB_TYPE,
        Properties.BLOCK_HALF,
        Properties.BLOCK_FACE,
        Properties.DOOR_HINGE,
        Properties.ORIENTATION,
        Properties.ROTATION,
        Properties.ATTACHMENT,
        Properties.HANGING,
        Properties.VERTICAL_DIRECTION
    );

    private PlacementPlanner() {}

    public static boolean isOriented(BlockState state) {
        for (Property<?> property : ORIENTATION) {
            if (state.contains(property)) return true;
        }
        return false;
    }

    /** True when a single slab is in the world and the schematic wants a double slab. */
    public static boolean canMergeSlab(BlockState current, BlockState wanted) {
        return current.getBlock() == wanted.getBlock()
            && wanted.contains(Properties.SLAB_TYPE)
            && wanted.get(Properties.SLAB_TYPE) == SlabType.DOUBLE
            && current.get(Properties.SLAB_TYPE) != SlabType.DOUBLE;
    }

    public static Placement plan(BlockPos pos, BlockState wanted, ItemStack stack, double range, boolean rotate, boolean airPlace) {
        if (!(stack.getItem() instanceof BlockItem item)) return null;

        BlockState current = mc.world.getBlockState(pos);
        boolean merge = canMergeSlab(current, wanted);

        List<BlockHitResult> clicks = new ArrayList<>();
        if (merge) {
            Direction face = current.get(Properties.SLAB_TYPE) == SlabType.BOTTOM ? Direction.UP : Direction.DOWN;
            clicks.add(new BlockHitResult(Vec3d.ofCenter(pos), face, pos, false));
        } else {
            for (Direction side : Direction.values()) {
                BlockPos neighbor = pos.offset(side);
                BlockState state = mc.world.getBlockState(neighbor);
                if (state.isAir() || state.isReplaceable() || BlockUtils.isClickable(state.getBlock())) continue;
                addClicks(clicks, pos, neighbor, side);
            }

            // Air placing is only a fallback for blocks with nothing to click on.
            if (clicks.isEmpty() && airPlace) {
                for (Direction side : Direction.values()) addClicks(clicks, pos, pos, side);
            }
        }

        Vec3d eyes = mc.player.getEyePos();

        for (BlockHitResult hit : clicks) {
            if (eyes.distanceTo(hit.getPos()) > range) continue;

            if (!rotate) {
                Placement placement = test(item, stack, pos, wanted, hit, mc.player.getYaw(), mc.player.getPitch(), merge);
                if (placement != null) return placement;
                continue;
            }

            // Prefer looking straight at the clicked point.
            float lookYaw = (float) Rotations.getYaw(hit.getPos());
            float lookPitch = (float) Rotations.getPitch(hit.getPos());
            Placement placement = test(item, stack, pos, wanted, hit, lookYaw, lookPitch, merge);
            if (placement != null) return placement;

            if (!isOriented(wanted)) continue;

            // Signs, banners and heads have 16 rotations, everything else needs at most 4.
            int steps = wanted.contains(Properties.ROTATION) ? 16 : 4;
            for (int i = 0; i < steps; i++) {
                float yaw = -180 + i * (360f / steps);
                for (float pitch : new float[] { 0, 90, -90 }) {
                    placement = test(item, stack, pos, wanted, hit, yaw, pitch, merge);
                    if (placement != null) return placement;
                }
            }
        }

        return null;
    }

    /** Adds the center of the shared face and four points around it, which decide halves and door hinges. */
    private static void addClicks(List<BlockHitResult> clicks, BlockPos pos, BlockPos neighbor, Direction side) {
        Vec3d center = Vec3d.ofCenter(pos).add(side.getOffsetX() * 0.5, side.getOffsetY() * 0.5, side.getOffsetZ() * 0.5);
        Direction face = side.getOpposite();

        clicks.add(new BlockHitResult(center, face, neighbor, false));

        for (Direction along : Direction.values()) {
            if (along.getAxis() == side.getAxis()) continue;
            Vec3d point = center.add(along.getOffsetX() * 0.25, along.getOffsetY() * 0.25, along.getOffsetZ() * 0.25);
            clicks.add(new BlockHitResult(point, face, neighbor, false));
        }
    }

    private static Placement test(BlockItem item, ItemStack stack, BlockPos pos, BlockState wanted,
                                  BlockHitResult hit, float yaw, float pitch, boolean merge) {
        float oldYaw = mc.player.getYaw();
        float oldPitch = mc.player.getPitch();
        mc.player.setYaw(yaw);
        mc.player.setPitch(pitch);

        try {
            ItemPlacementContext context = new ItemPlacementContext(mc.player, Hand.MAIN_HAND, stack, hit);
            if (!context.getBlockPos().equals(pos) || !context.canPlace()) return null;

            BlockState result = ((BlockItemAccessor) item).printer$getPlacementState(context);
            return result != null && matches(result, wanted, merge) ? new Placement(hit, yaw, pitch) : null;
        } finally {
            mc.player.setYaw(oldYaw);
            mc.player.setPitch(oldPitch);
        }
    }

    private static boolean matches(BlockState result, BlockState wanted, boolean merge) {
        if (result.getBlock() != wanted.getBlock()) return false;

        for (Property<?> property : ORIENTATION) {
            if (!wanted.contains(property)) continue;

            // A double slab starts as one half; the second half is merged in later.
            if (property == Properties.SLAB_TYPE && !merge && wanted.get(Properties.SLAB_TYPE) == SlabType.DOUBLE) continue;

            if (!result.contains(property) || !wanted.get(property).equals(result.get(property))) return false;
        }

        return true;
    }
}
