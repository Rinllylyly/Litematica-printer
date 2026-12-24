package printertest;

import com.rinllylyly.litematicaprinter.modules.PrinterModule;
import fi.dy.masa.litematica.world.SchematicWorldHandler;
import fi.dy.masa.litematica.world.WorldSchematic;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.block.BlockState;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.property.Property;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Lets the real module build small schematics on the integrated server and compares the result. */
public class PrinterGameTest implements FabricClientGameTest {
    private static final Set<String> CHECKED = Set.of("facing", "axis", "half", "type", "face", "hinge",
        "orientation", "rotation", "attachment", "hanging", "vertical_direction", "shape", "part");

    private final List<String> failures = new ArrayList<>();

    /** Entries are "dx dy dz state". Each target gets stone on its west and north side. */
    private record Scenario(String name, boolean supports, List<String> wanted, List<String> existing) {}

    private static Scenario s(String name, String... wanted) {
        return new Scenario(name, true, List.of(wanted), List.of());
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        List<Scenario> scenarios = List.of(
            s("logs_slabs_pull", "-2 0 -2 oak_log[axis=x]", "0 0 -2 oak_log[axis=y]", "2 0 -2 oak_log[axis=z]",
                "-2 0 0 oak_slab[type=bottom]", "2 0 0 oak_slab[type=top]", "-2 0 2 oak_slab[type=double]",
                "0 0 2 stone", "2 0 2 cobblestone"),
            s("stairs", "-2 0 -2 oak_stairs[facing=north,half=bottom]", "0 0 -2 oak_stairs[facing=south,half=bottom]",
                "2 0 -2 oak_stairs[facing=east,half=bottom]", "-2 0 0 oak_stairs[facing=west,half=bottom]",
                "2 0 0 oak_stairs[facing=north,half=top]", "-2 0 2 oak_stairs[facing=south,half=top]",
                "0 0 2 oak_stairs[facing=east,half=top]", "2 0 2 oak_stairs[facing=west,half=top]"),
            s("look_direction", "-2 0 -2 piston[facing=up]", "0 0 -2 piston[facing=north]", "2 0 -2 piston[facing=east]",
                "-2 0 0 observer[facing=up]", "2 0 0 observer[facing=west]", "-2 0 2 dispenser[facing=south]",
                "0 0 2 sticky_piston[facing=west]", "2 0 2 dropper[facing=up]"),
            s("containers", "-2 0 -2 furnace[facing=north]", "0 0 -2 furnace[facing=east]", "2 0 -2 chest[facing=south]",
                "-2 0 0 hopper[facing=down]", "-2 0 2 hopper[facing=west]", "0 0 2 barrel[facing=up]",
                "2 0 0 chest[facing=west,type=right]", "2 0 1 chest[facing=west,type=left]"),
            s("attached", "-2 0 -2 wall_torch[facing=east]", "0 0 -2 lever[face=floor,facing=east]",
                "2 0 -2 lever[face=wall,facing=south]", "-2 0 0 oak_trapdoor[facing=east,half=bottom]",
                "2 0 0 oak_trapdoor[facing=south,half=top]", "-2 0 2 oak_door[facing=north,half=lower,hinge=left]",
                "-2 1 2 oak_door[facing=north,half=upper,hinge=left]", "0 0 2 oak_sign[rotation=5]",
                "2 0 2 repeater[facing=west]"),
            s("misc", "-2 0 -2 rail[shape=north_south]", "0 0 -2 rail[shape=east_west]", "2 0 -2 torch",
                "-2 0 0 anvil[facing=east]", "2 0 0 lantern[hanging=false]", "-2 0 2 end_rod[facing=south]",
                "0 0 2 comparator[facing=south]", "2 0 2 oak_slab[type=double]"),
            s("more_blocks", "-2 0 -2 red_bed[facing=east,part=foot]", "-1 0 -2 red_bed[facing=east,part=head]",
                "2 0 -2 ladder[facing=east]", "-2 0 0 bell[attachment=floor,facing=north]",
                "2 0 0 grindstone[face=wall,facing=south]", "-2 0 2 stone_button[face=wall,facing=east]",
                "0 0 2 purple_glazed_terracotta[facing=west]", "2 0 2 shulker_box[facing=up]", "0 0 -2 lectern[facing=south]"),
            s("even_more", "-2 0 -2 skeleton_skull[rotation=3]", "0 0 -2 white_banner[rotation=7]",
                "2 0 -2 oak_fence_gate[facing=east]", "-2 0 0 quartz_pillar[axis=x]", "2 0 0 crafter[orientation=north_up]",
                "-2 0 2 amethyst_cluster[facing=east]", "0 0 2 oak_wall_sign[facing=south]", "2 0 2 powered_rail[shape=east_west]"),
            // Run with the fastest settings.
            s("fast_settings", "-2 0 -2 stone", "0 0 -2 cobblestone", "2 0 -2 dirt", "-2 0 0 oak_stairs[facing=east]",
                "2 0 0 oak_stairs[facing=west]", "-2 0 2 piston[facing=south]", "0 0 2 observer[facing=north]", "2 0 2 oak_log[axis=x]"),
            new Scenario("do_not_click_redstone", false,
                List.of("2 1 0 stone", "0 1 2 stone"),
                List.of("2 0 0 repeater[delay=1]", "0 0 2 comparator[mode=compare]"))
        );

        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            world.getServer().runCommand("fill -6 99 -6 6 99 6 stone");
            world.getServer().runCommand("tp @a 0.5 100 0.5 0 0");
            world.getServer().runCommand("gamemode survival @a");
            context.waitTicks(40);

            for (Scenario scenario : scenarios) run(context, world, scenario);
        }

        System.out.println("[PRINTERTEST] total failures: " + failures.size());
        if (!failures.isEmpty()) throw new AssertionError(String.join("\n", failures));
    }

    @SuppressWarnings("unchecked")
    private static void setInt(PrinterModule module, String name, int value) {
        ((Setting<Integer>) module.settings.get(name)).set(value);
    }

    private static BlockState parse(String state) {
        try {
            return BlockArgumentParser.block(Registries.BLOCK, state, false).blockState();
        } catch (Exception e) {
            throw new IllegalArgumentException(state, e);
        }
    }

    private static BlockPos pos(String[] parts) {
        return new BlockPos(Integer.parseInt(parts[0]), 100 + Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    }

    private void run(ClientGameTestContext context, TestSingleplayerContext world, Scenario scenario) {
        System.out.println("[PRINTERTEST] scenario " + scenario.name());
        world.getServer().runCommand("fill -6 100 -6 6 103 6 air");
        world.getServer().runCommand("fill -6 99 -6 6 99 6 stone");
        world.getServer().runCommand("kill @e[type=item]");
        world.getServer().runCommand("clear @a");
        context.waitTicks(10);

        Map<BlockPos, BlockState> wanted = new LinkedHashMap<>();
        for (String entry : scenario.wanted()) {
            String[] parts = entry.split(" ", 4);
            wanted.put(pos(parts), parse(parts[3]));
        }

        if (scenario.supports()) {
            for (BlockPos pos : wanted.keySet()) {
                for (BlockPos support : List.of(pos.west(), pos.north())) {
                    if (pos.getY() == 100 && !wanted.containsKey(support)) {
                        world.getServer().runCommand("setblock " + support.getX() + " " + support.getY() + " " + support.getZ() + " stone");
                    }
                }
            }
        }
        for (String entry : scenario.existing()) {
            String[] parts = entry.split(" ", 4);
            BlockPos pos = pos(parts);
            world.getServer().runCommand("setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + parts[3]);
        }

        List<Item> items = wanted.values().stream().map(state -> state.getBlock().asItem())
            .filter(item -> item != Items.AIR).distinct().toList();
        world.getServer().runOnServer(server -> {
            ServerPlayerEntity player = server.getPlayerManager().getPlayerList().getFirst();
            // The last item goes to the main inventory, with a full hotbar, to exercise pulling.
            for (int i = 0; i < items.size() - 1; i++) player.getInventory().setStack(i < 9 ? i : i + 1, new ItemStack(items.get(i), 16));
            for (int i = Math.min(items.size() - 1, 9); i < 9; i++) player.getInventory().setStack(i, new ItemStack(Items.STICK));
            player.getInventory().setStack(20, new ItemStack(items.getLast(), 16));
        });
        context.waitTicks(10);

        context.runOnClient(client -> {
            WorldSchematic schematic = SchematicWorldHandler.getSchematicWorld();
            for (int x = -1; x <= 0; x++) for (int z = -1; z <= 0; z++) {
                schematic.getChunkProvider().loadChunk(x, z);
            }
            for (int x = -6; x <= 6; x++) for (int y = 100; y <= 103; y++) for (int z = -6; z <= 6; z++) {
                BlockPos pos = new BlockPos(x, y, z);
                schematic.setBlockState(pos, wanted.getOrDefault(pos, parse("air")), 18);
            }
            for (Map.Entry<BlockPos, BlockState> entry : wanted.entrySet()) {
                BlockState stored = schematic.getBlockState(entry.getKey());
                if (stored.getBlock() != entry.getValue().getBlock()) throw new AssertionError("schematic setup failed at " + entry.getKey());
            }
            PrinterModule module = Modules.get().get(PrinterModule.class);
            boolean fast = scenario.name().equals("fast_settings");
            setInt(module, "blocks-per-tick", fast ? 8 : 1);
            setInt(module, "delay", fast ? 0 : 1);
            module.toggle();
        });

        // One attempt only for the redstone check: repeated clicks would cycle the delay back to its start.
        context.waitTicks(scenario.name().equals("do_not_click_redstone") ? 8 : 400);

        context.runOnClient(client -> {
            if (client.currentScreen != null) {
                fail(scenario, "a screen is open: " + client.currentScreen.getClass().getSimpleName());
                client.setScreen(null);
            }
            Modules.get().get(PrinterModule.class).toggle();
        });
        context.waitTicks(10);

        for (Map.Entry<BlockPos, BlockState> entry : wanted.entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState expected = scenario.name().equals("do_not_click_redstone") ? null : entry.getValue();
            if (expected == null) continue;
            BlockState actual = world.getServer().computeOnServer(server -> server.getOverworld().getBlockState(pos));
            if (!same(expected, actual)) fail(scenario, pos.toShortString() + " wanted " + expected + " got " + actual);
        }
        for (String entry : scenario.existing()) {
            String[] parts = entry.split(" ", 4);
            BlockPos pos = pos(parts);
            BlockState expected = parse(parts[3]);
            BlockState actual = world.getServer().computeOnServer(server -> server.getOverworld().getBlockState(pos));
            boolean unchanged = actual.getBlock() == expected.getBlock()
                && actual.getProperties().stream()
                    .filter(property -> property.getName().equals("delay") || property.getName().equals("mode"))
                    .allMatch(property -> value(actual, property).equals(value(expected, property)));
            if (!unchanged) fail(scenario, "existing block was changed: " + expected + " became " + actual);
        }
    }

    private static <T extends Comparable<T>> Object value(BlockState state, Property<T> property) {
        return state.get(property);
    }

    private static boolean same(BlockState expected, BlockState actual) {
        if (expected.getBlock() != actual.getBlock()) return false;
        for (Property<?> property : expected.getProperties()) {
            String name = property.getName();
            if (!CHECKED.contains(name)) continue;
            // Stair shape follows from neighbors.
            if (name.equals("shape") && expected.getBlock().getTranslationKey().contains("stairs")) continue;
            if (!value(expected, property).equals(value(actual, property))) return false;
        }
        return true;
    }

    private void fail(Scenario scenario, String message) {
        String line = scenario.name() + ": " + message;
        System.out.println("[PRINTERTEST] FAIL " + line);
        failures.add(line);
    }
}
