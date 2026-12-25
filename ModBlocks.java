package dev.scp.tycoon;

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
import dev.scp.tycoon.FoundationData;
import dev.scp.tycoon.FoundationState;
import dev.scp.tycoon.Structures;
import dev.scp.tycoon.WorldOps;
import dev.scp.tycoon.Net;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.util.math.Vec3d;
import dev.scp.tycoon.entity.ScpEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;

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
        LIFT = reg("lift_pad", new LiftBlock(metal()));
        SECURITY_CAMERA = reg("security_camera", new Block(metal().strength(1.5f, 6f)));
        BEACON = Registry.register(Registries.ITEM, ScpTycoon.id("containment_beacon"), new BeaconItem(new FabricItemSettings().maxCount(16)));

        Registry.register(Registries.ITEM_GROUP, ScpTycoon.id("main"), FabricItemGroup.builder()
                .icon(() -> new ItemStack(DIRECTOR_CONSOLE))
                .displayName(Text.literal("SCP: Foundation Tycoon"))
                .entries((ctx, entries) -> { ALL.forEach(b -> entries.add(b.asItem())); entries.add(BEACON); })
                .build());
    }
}

/** Блок-терминал: ПКМ открывает меню Фонда на нужной вкладке. */
class TerminalBlock extends Block {
    private final int tab;

    public TerminalBlock(Settings settings, int tab) {
        super(settings);
        this.tab = tab;
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!world.isClient && player instanceof ServerPlayerEntity sp) {
            FoundationState st = FoundationState.get(sp.server);
            FoundationData d = st.of(sp.getUuid());
            int t = tab;
            if (tab == 100) {
                int c = d.baseBuilt ? Structures.cellAtPanel(WorldOps.under(d), pos) : -1;
                t = c < 0 ? 4 : 100 + c;
            }
            Net.sendState(sp, d, t);
        }
        return ActionResult.success(world.isClient);
    }
}

/** Лифт между поверхностью и подземным уровнем: ПКМ по площадке. */
class LiftBlock extends Block {
    public LiftBlock(Settings s) { super(s); }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
        if (!world.isClient && player instanceof ServerPlayerEntity sp) {
            FoundationData d = FoundationState.get(sp.server).of(sp.getUuid());
            if (!d.baseBuilt) return ActionResult.PASS;
            BlockPos o = WorldOps.baseOrigin(d);
            boolean down = sp.getY() > o.getY() - 6;
            if (down && d.outage > 0) { sp.sendMessage(Text.literal("§eЛифт обесточен (блэкаут). Используйте лестницу."), true); return ActionResult.FAIL; }
            Vec3d t = Structures.liftPos(o, down);
            sp.teleport(sp.getServerWorld(), t.x, t.y, t.z, sp.getYaw(), sp.getPitch());
            sp.sendMessage(Text.literal(down ? "§7Лифт спускается на подземный уровень…" : "§7Лифт поднимается на поверхность…"), true);
        }
        return ActionResult.success(world.isClient);
    }
}

/** Маяк содержания: ПКМ по дикой аномалии вызывает группу захвата и отправляет её в свободную камеру. */
class BeaconItem extends Item {
    public BeaconItem(Settings s) { super(s); }

    @Override
    public ActionResult useOnEntity(ItemStack stack, PlayerEntity user, LivingEntity entity, Hand hand) {
        if (user.getWorld().isClient) return ActionResult.SUCCESS;
        if (!(entity instanceof ScpEntity scp) || !(user instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
        if (scp.getState() != ScpEntity.WILD) { sp.sendMessage(Text.literal("Эта аномалия уже под контролем."), true); return ActionResult.FAIL; }
        FoundationState st = FoundationState.get(sp.server);
        FoundationData d = st.of(sp.getUuid());
        String err = WorldOps.captureWild(sp, d, scp);
        if (err != null) { sp.sendMessage(Text.literal("§c" + err), true); return ActionResult.FAIL; }
        stack.decrement(1);
        st.markDirty();
        Net.sendState(sp, d, -1);
        return ActionResult.SUCCESS;
    }
}
