package dev.scp.tycoon;

import dev.scp.tycoon.block.TerminalBlock;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public final class ModBlocks {
    private static final List<Block> ALL = new ArrayList<>();

    public static Block DIRECTOR_CONSOLE, RESEARCH_TERMINAL, CONTAINMENT_CELL, STEEL_PLATE,
            REINFORCED_CONCRETE, HAZARD_STRIPES, INDUSTRIAL_LIGHT, SECURITY_CAMERA, AIRLOCK, MONITOR, CONTROL_PANEL, LIFT;
    public static net.minecraft.item.Item BEACON;

    private ModBlocks() { }

    private static FabricBlockSettings metal() {
        return FabricBlockSettings.create().mapColor(MapColor.IRON_GRAY).strength(3.0f, 12.0f).sounds(BlockSoundGroup.METAL);
    }

    private static Block reg(String name, Block b) {
        Registry.register(Registries.BLOCK, ScpTycoon.id(name), b);
        Registry.register(Registries.ITEM, ScpTycoon.id(name), new BlockItem(b, new FabricItemSettings()));
        ALL.add(b);
        return b;
    }

    public static void register() {
        DIRECTOR_CONSOLE = reg("director_console", new TerminalBlock(metal(), 0));
        CONTAINMENT_CELL = reg("containment_cell", new TerminalBlock(metal(), 3));
        RESEARCH_TERMINAL = reg("research_terminal", new TerminalBlock(metal(), 5));
        STEEL_PLATE = reg("steel_plate", new Block(metal()));
        REINFORCED_CONCRETE = reg("reinforced_concrete",
                new Block(FabricBlockSettings.create().mapColor(MapColor.STONE_GRAY).strength(4.0f, 30.0f).sounds(BlockSoundGroup.STONE)));
        HAZARD_STRIPES = reg("hazard_stripes", new Block(metal()));
        INDUSTRIAL_LIGHT = reg("industrial_light", new Block(metal().luminance(s -> 14)));

        AIRLOCK = reg("airlock_door", new Block(FabricBlockSettings.create().mapColor(MapColor.IRON_GRAY).strength(-1.0f, 3_600_000f).sounds(BlockSoundGroup.METAL)));
        MONITOR = reg("monitor", new TerminalBlock(metal(), 3));
        CONTROL_PANEL = reg("control_panel", new TerminalBlock(metal(), 100));
        LIFT = reg("lift_pad", new dev.scp.tycoon.block.LiftBlock(metal()));
        SECURITY_CAMERA = reg("security_camera", new Block(metal().strength(1.5f, 6f)));
        BEACON = Registry.register(Registries.ITEM, ScpTycoon.id("containment_beacon"), new dev.scp.tycoon.BeaconItem(new FabricItemSettings().maxCount(16)));

        Registry.register(Registries.ITEM_GROUP, ScpTycoon.id("main"), FabricItemGroup.builder()
                .icon(() -> new ItemStack(DIRECTOR_CONSOLE))
                .displayName(Text.literal("SCP: Foundation Tycoon"))
                .entries((ctx, entries) -> { ALL.forEach(b -> entries.add(b.asItem())); entries.add(BEACON); })
                .build());
    }
}
