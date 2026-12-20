package dev.scp.tycoon;

import dev.scp.tycoon.block.TerminalBlock;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public final class ModBlocks {
    private static final List<Block> ALL = new ArrayList<>();

    public static Item SCP173_SPAWN_EGG, SCP049_SPAWN_EGG, SCP096_SPAWN_EGG, SCIENTIST_SPAWN_EGG, GUARD_SPAWN_EGG, CLASS_D_SPAWN_EGG;
    public static Block DIRECTOR_CONSOLE, RESEARCH_TERMINAL, CONTAINMENT_CELL, STEEL_PLATE,
            REINFORCED_CONCRETE, HAZARD_STRIPES, INDUSTRIAL_LIGHT;
    public static Block CCTV_CAMERA, CCTV_MONITOR;
    public static Block CONCRETE_FLOOR, CONCRETE_WALL, REINFORCED_GLASS, SECURITY_DOOR,
            CLASS_D_CELL, LABORATORY, POWER_GENERATOR, VENTILATION, MEDICAL_BAY,
            CAFETERIA, GUARD_POST, ANOMALY_SCANNER, SCP_CONTAINMENT_FRAME;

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
        CONTAINMENT_CELL = reg("containment_cell", new TerminalBlock(metal(), 2));
        RESEARCH_TERMINAL = reg("research_terminal", new TerminalBlock(metal(), 3));
        STEEL_PLATE = reg("steel_plate", new Block(metal()));
        REINFORCED_CONCRETE = reg("reinforced_concrete",
                new Block(FabricBlockSettings.create().mapColor(MapColor.STONE_GRAY).strength(4.0f, 30.0f).sounds(BlockSoundGroup.STONE)));
        HAZARD_STRIPES = reg("hazard_stripes", new Block(metal()));
        INDUSTRIAL_LIGHT = reg("industrial_light", new Block(metal().luminance(s -> 14)));

        CONCRETE_FLOOR = reg("concrete_floor", new Block(FabricBlockSettings.create().mapColor(MapColor.STONE_GRAY).strength(3.5f, 24.0f)));
        CONCRETE_WALL = reg("concrete_wall", new Block(FabricBlockSettings.create().mapColor(MapColor.STONE_GRAY).strength(4.5f, 30.0f)));
        REINFORCED_GLASS = reg("reinforced_glass", new Block(FabricBlockSettings.create().mapColor(MapColor.LIGHT_BLUE).strength(3.0f, 18.0f).nonOpaque()));
        SECURITY_DOOR = reg("security_door", new Block(metal().nonOpaque()));
        CLASS_D_CELL = reg("class_d_cell", new TerminalBlock(metal(), 1));
        LABORATORY = reg("laboratory", new TerminalBlock(metal(), 3));
        POWER_GENERATOR = reg("power_generator", new Block(metal().luminance(s -> 5)));
        CCTV_CAMERA = reg("cctv_camera", new Block(metal().luminance(s -> 3)));
        CCTV_MONITOR = reg("cctv_monitor", new Block(metal().luminance(s -> 5)));
        CCTV_CAMERA = reg("cctv_camera", new Block(metal().luminance(s -> 3)));
        CCTV_MONITOR = reg("cctv_monitor", new Block(metal().luminance(s -> 5)));
        VENTILATION = reg("ventilation", new Block(metal()));
        MEDICAL_BAY = reg("medical_bay", new TerminalBlock(metal(), 1));
        CAFETERIA = reg("cafeteria", new Block(metal()));
        GUARD_POST = reg("guard_post", new TerminalBlock(metal(), 1));
        ANOMALY_SCANNER = reg("anomaly_scanner", new TerminalBlock(metal(), 6));
        SCP_CONTAINMENT_FRAME = reg("scp_containment_frame", new Block(metal()));

        SCP173_SPAWN_EGG = Registry.register(Registries.ITEM, ScpTycoon.id("scp_173_spawn_egg"), new SpawnEggItem(dev.scp.tycoon.entity.ModEntities.SCP_173, 0x8B8178, 0x3B302B, new FabricItemSettings()));
        SCP049_SPAWN_EGG = Registry.register(Registries.ITEM, ScpTycoon.id("scp_049_spawn_egg"), new SpawnEggItem(dev.scp.tycoon.entity.ModEntities.SCP_049, 0x34383C, 0xD8D0B8, new FabricItemSettings()));
        SCP096_SPAWN_EGG = Registry.register(Registries.ITEM, ScpTycoon.id("scp_096_spawn_egg"), new SpawnEggItem(dev.scp.tycoon.entity.ModEntities.SCP_096, 0xC8C0B5, 0x8A1717, new FabricItemSettings()));
        SCIENTIST_SPAWN_EGG = Registry.register(Registries.ITEM, ScpTycoon.id("scientist_spawn_egg"), new SpawnEggItem(dev.scp.tycoon.entity.ModEntities.SCIENTIST, 0xD8D2B9, 0x34465C, new FabricItemSettings()));
        GUARD_SPAWN_EGG = Registry.register(Registries.ITEM, ScpTycoon.id("guard_spawn_egg"), new SpawnEggItem(dev.scp.tycoon.entity.ModEntities.GUARD, 0x303943, 0x9A2525, new FabricItemSettings()));
        CLASS_D_SPAWN_EGG = Registry.register(Registries.ITEM, ScpTycoon.id("class_d_spawn_egg"), new SpawnEggItem(dev.scp.tycoon.entity.ModEntities.CLASS_D, 0xC06A32, 0xE7B27A, new FabricItemSettings()));
        Registry.register(Registries.ITEM_GROUP, ScpTycoon.id("main"), FabricItemGroup.builder()
                .icon(() -> new ItemStack(DIRECTOR_CONSOLE))
                .displayName(Text.literal("SCP: Foundation Tycoon"))
                .entries((ctx, entries) -> { ALL.forEach(b -> entries.add(b.asItem())); entries.add(SCP173_SPAWN_EGG); entries.add(SCP049_SPAWN_EGG); entries.add(SCP096_SPAWN_EGG); entries.add(SCIENTIST_SPAWN_EGG); entries.add(GUARD_SPAWN_EGG); entries.add(CLASS_D_SPAWN_EGG); })
                .build());
    }
}
