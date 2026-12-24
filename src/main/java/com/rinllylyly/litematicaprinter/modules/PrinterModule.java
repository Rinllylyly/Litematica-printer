package com.rinllylyly.litematicaprinter.modules;

import com.rinllylyly.litematicaprinter.PrinterAddon;
import com.rinllylyly.litematicaprinter.print.Placement;
import com.rinllylyly.litematicaprinter.print.PlacementPlanner;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import meteordevelopment.meteorclient.events.game.OpenScreenEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.AbstractSignBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.FallingBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.gui.screen.ingame.AbstractSignEditScreen;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PrinterModule extends Module {
    public enum Order {
        BottomUp,
        Closest
    }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgInventory = settings.createGroup("Inventory");
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Double> range = sgGeneral.add(new DoubleSetting.Builder()
        .name("range")
        .description("Maximum distance from your eyes to the clicked point.")
        .defaultValue(4.5)
        .range(1, 5.5)
        .sliderRange(1, 5.5)
        .build()
    );

    private final Setting<Integer> delay = sgGeneral.add(new IntSetting.Builder()
        .name("delay")
        .description("Ticks to wait between placements.")
        .defaultValue(1)
        .range(0, 40)
        .sliderRange(0, 20)
        .build()
    );

    private final Setting<Integer> blocksPerTick = sgGeneral.add(new IntSetting.Builder()
        .name("blocks-per-tick")
        .description("Maximum blocks placed in one tick. High values can get you kicked.")
        .defaultValue(1)
        .range(1, 8)
        .sliderRange(1, 8)
        .build()
    );

    private final Setting<Order> order = sgGeneral.add(new EnumSetting.Builder<Order>()
        .name("order")
        .description("Which missing blocks are placed first.")
        .defaultValue(Order.BottomUp)
        .build()
    );

    private final Setting<Boolean> rotate = sgGeneral.add(new BoolSetting.Builder()
        .name("rotate")
        .description("Rotate on the server side. Needed to orient blocks such as stairs and pistons.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> rotationDelay = sgGeneral.add(new IntSetting.Builder()
        .name("rotation-delay")
        .description("Ticks to look in a direction before placing an oriented block. Raise it if blocks face the wrong way.")
        .defaultValue(2)
        .range(0, 10)
        .sliderRange(0, 10)
        .visible(rotate::get)
        .build()
    );

    private final Setting<Boolean> airPlace = sgGeneral.add(new BoolSetting.Builder()
        .name("air-place")
        .description("Place blocks that have no neighbor to click on. Many servers reject this.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> renderLayers = sgGeneral.add(new BoolSetting.Builder()
        .name("respect-render-layers")
        .description("Only print the layers Litematica is currently showing.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> pauseOnUse = sgGeneral.add(new BoolSetting.Builder()
        .name("pause-on-use")
        .description("Pause while you are eating or using an item.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> fromInventory = sgInventory.add(new BoolSetting.Builder()
        .name("pull-from-inventory")
        .description("Move missing blocks from your inventory into the hotbar.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> pullSlot = sgInventory.add(new IntSetting.Builder()
        .name("pull-slot")
        .description("Hotbar slot that receives pulled blocks when the hotbar is full.")
        .defaultValue(9)
        .range(1, 9)
        .sliderRange(1, 9)
        .visible(fromInventory::get)
        .build()
    );

    private final Setting<Boolean> swapBack = sgInventory.add(new BoolSetting.Builder()
        .name("swap-back")
        .description("Return to your previous hotbar slot after placing.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> render = sgRender.add(new BoolSetting.Builder()
        .name("render")
        .description("Highlight blocks as they are placed.")
        .defaultValue(true)
        .build()
    );

    private final Setting<ShapeMode> shapeMode = sgRender.add(new EnumSetting.Builder<ShapeMode>()
        .name("shape-mode")
        .description("How the highlight is drawn.")
        .defaultValue(ShapeMode.Both)
        .visible(render::get)
        .build()
    );

    private final Setting<SettingColor> sideColor = sgRender.add(new ColorSetting.Builder()
        .name("side-color")
        .description("Color of the highlight sides.")
        .defaultValue(new SettingColor(80, 200, 255, 40))
        .visible(render::get)
        .build()
    );

    private final Setting<SettingColor> lineColor = sgRender.add(new ColorSetting.Builder()
        .name("line-color")
        .description("Color of the highlight lines.")
        .defaultValue(new SettingColor(80, 200, 255, 255))
        .visible(render::get)
        .build()
    );

    /** Ticks a position is ignored after an attempt, so the server has time to answer. */
    private static final int RETRY_TICKS = 10;

    private final Map<BlockPos, Integer> cooldowns = new HashMap<>();
    private int timer;
    /** While positive, the sign editor opened by a printed sign is suppressed. */
    private int signTicks;

    // An oriented block that is waiting for the server to see the new rotation.
    private BlockPos pendingPos;
    private Item pendingItem;
    private int pendingTicks;

    public PrinterModule() {
        super(PrinterAddon.CATEGORY, "litematica-printer", "Automatically builds the loaded Litematica schematic.");
    }

    @Override
    public void onActivate() {
        reset();
    }

    @Override
    public void onDeactivate() {
        reset();
    }

    private void reset() {
        cooldowns.clear();
        timer = 0;
        signTicks = 0;
        pendingPos = null;
        pendingItem = null;
    }

    @EventHandler
    private void onOpenScreen(OpenScreenEvent event) {
        if (signTicks > 0 && event.screen instanceof AbstractSignEditScreen) event.cancel();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;

        cooldowns.entrySet().removeIf(entry -> {
            entry.setValue(entry.getValue() - 1);
            return entry.getValue() <= 0;
        });

        if (signTicks > 0) signTicks--;
        PlacementPlanner.resetBudget();

        World schematic = SchematicWorldHandler.getSchematicWorld();
        if (schematic == null || mc.player.isSpectator()) return;
        if (mc.player.currentScreenHandler != mc.player.playerScreenHandler) return;
        if (pauseOnUse.get() && mc.player.isUsingItem()) return;

        if (pendingPos != null) {
            tickPending(schematic);
            return;
        }

        if (timer > 0) {
            timer--;
            return;
        }

        int placed = 0;
        int pullSource = -1;

        for (BlockPos pos : findMissing(schematic)) {
            if (placed >= blocksPerTick.get() || !PlacementPlanner.hasBudget()) break;

            BlockState wanted = schematic.getBlockState(pos);
            Item item = wanted.getBlock().asItem();

            int slot = findHotbar(item);
            if (slot == -1 && fromInventory.get()) slot = findMain(item);
            if (slot == -1) continue;

            Placement placement = plan(pos, wanted, slot);
            if (placement == null) {
                cooldowns.put(pos, RETRY_TICKS);
                continue;
            }

            // Blocks already in the hotbar go first. Only pull an item for a block that can actually be placed.
            if (slot >= 9) {
                if (pullSource == -1) pullSource = slot;
                continue;
            }

            if (rotate.get() && rotationDelay.get() > 0 && PlacementPlanner.isOriented(wanted)) {
                // Finish the simple blocks of this tick first; they would override the rotation.
                if (placed > 0) break;

                pendingPos = pos;
                pendingItem = item;
                pendingTicks = rotationDelay.get();
                Rotations.rotate(placement.yaw(), placement.pitch(), 50);
                return;
            }

            place(pos, item, placement);
            placed++;
        }

        if (placed > 0) timer = delay.get();
        else if (pullSource != -1 && pull(pullSource)) timer = 3; // Give the server time to sync the move.
    }

    private void tickPending(World schematic) {
        BlockState wanted = schematic.getBlockState(pendingPos);
        int slot = findHotbar(pendingItem);
        Placement placement = null;

        if (wanted.getBlock().asItem() == pendingItem && slot != -1 && needsPlacing(pendingPos, wanted)) {
            placement = plan(pendingPos, wanted, slot);
        }

        if (placement == null) {
            cooldowns.put(pendingPos, RETRY_TICKS);
            pendingPos = null;
            return;
        }

        if (--pendingTicks > 0) {
            Rotations.rotate(placement.yaw(), placement.pitch(), 50);
            return;
        }

        place(pendingPos, pendingItem, placement);
        pendingPos = null;
        timer = delay.get();
    }

    private Placement plan(BlockPos pos, BlockState wanted, int slot) {
        ItemStack stack = mc.player.getInventory().getStack(slot);
        return PlacementPlanner.plan(pos, wanted, stack, range.get(), rotate.get(), airPlace.get());
    }

    private boolean needsPlacing(BlockPos pos, BlockState wanted) {
        if (wanted.isAir() || wanted.getBlock().asItem() == Items.AIR) return false;

        // The second half of doors, tall plants and beds appears on its own.
        if (wanted.contains(Properties.DOUBLE_BLOCK_HALF) && wanted.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) return false;
        if (wanted.contains(Properties.BED_PART) && wanted.get(Properties.BED_PART) == BedPart.HEAD) return false;

        BlockState current = mc.world.getBlockState(pos);
        if (PlacementPlanner.canMergeSlab(current, wanted)) return true;
        if (current.getBlock() == wanted.getBlock() || !current.isReplaceable()) return false;

        // Do not drop sand or gravel into empty space.
        if (wanted.getBlock() instanceof FallingBlock && mc.world.getBlockState(pos.down()).isReplaceable()) return false;

        // Skip blocks with nothing to click on before spending time on them.
        return airPlace.get() || PlacementPlanner.hasSupport(pos);
    }

    private List<BlockPos> findMissing(World schematic) {
        Vec3d eyes = mc.player.getEyePos();
        BlockPos center = BlockPos.ofFloored(eyes);
        int radius = MathHelper.ceil(range.get()) + 1;
        double maxDistance = (range.get() + 1) * (range.get() + 1);

        List<BlockPos> missing = new ArrayList<>();

        for (BlockPos mutable : BlockPos.iterate(center.add(-radius, -radius, -radius), center.add(radius, radius, radius))) {
            if (eyes.squaredDistanceTo(Vec3d.ofCenter(mutable)) > maxDistance) continue;
            if (!World.isValid(mutable) || cooldowns.containsKey(mutable)) continue;
            if (renderLayers.get() && !DataManager.getRenderLayerRange().isPositionWithinRange(mutable)) continue;
            if (!needsPlacing(mutable, schematic.getBlockState(mutable))) continue;

            missing.add(mutable.toImmutable());
        }

        Comparator<BlockPos> closest = Comparator.comparingDouble(pos -> eyes.squaredDistanceTo(Vec3d.ofCenter(pos)));
        if (order.get() == Order.BottomUp) {
            Comparator<BlockPos> lowest = Comparator.comparingInt(BlockPos::getY);
            missing.sort(lowest.thenComparing(closest));
        } else {
            missing.sort(closest);
        }

        return missing;
    }

    private int findHotbar(Item item) {
        for (int slot = 0; slot < 9; slot++) {
            if (mc.player.getInventory().getStack(slot).isOf(item)) return slot;
        }
        return -1;
    }

    private int findMain(Item item) {
        for (int slot = 9; slot < 36; slot++) {
            if (mc.player.getInventory().getStack(slot).isOf(item)) return slot;
        }
        return -1;
    }

    private boolean pull(int slot) {
        if (!mc.player.currentScreenHandler.getCursorStack().isEmpty()) return false;

        int target = pullSlot.get() - 1;
        for (int hotbar = 0; hotbar < 9; hotbar++) {
            if (mc.player.getInventory().getStack(hotbar).isEmpty()) {
                target = hotbar;
                break;
            }
        }

        InvUtils.move().from(slot).toHotbar(target);
        return true;
    }

    private void place(BlockPos pos, Item item, Placement placement) {
        cooldowns.put(pos, RETRY_TICKS);

        Runnable action = () -> {
            // With rotations this runs later in the tick, so check again.
            if (!isActive() || mc.player == null || mc.interactionManager == null) return;
            int slot = findHotbar(item);
            if (slot == -1) return;

            float yaw = mc.player.getYaw();
            float pitch = mc.player.getPitch();
            mc.player.setYaw(placement.yaw());
            mc.player.setPitch(placement.pitch());

            if (item instanceof BlockItem blockItem && blockItem.getBlock() instanceof AbstractSignBlock) signTicks = 40;

            InvUtils.swap(slot, swapBack.get());
            BlockUtils.interact(placement.hit(), Hand.MAIN_HAND, true);
            if (swapBack.get()) InvUtils.swapBack();

            mc.player.setYaw(yaw);
            mc.player.setPitch(pitch);

            if (render.get()) {
                RenderUtils.renderTickingBlock(pos, sideColor.get(), lineColor.get(), shapeMode.get(), 0, 8, true, false);
            }
        };

        if (rotate.get()) Rotations.rotate(placement.yaw(), placement.pitch(), 50, action);
        else action.run();
    }
}
