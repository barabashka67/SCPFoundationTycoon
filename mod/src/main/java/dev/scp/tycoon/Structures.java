package dev.scp.tycoon;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.util.math.Direction;
import net.minecraft.block.Blocks;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/** Процедурная постройка базы и секторов. Координаты относительны центру базы o (o.y = уровень пола). */
public final class Structures {
    public static final class Sec {
        public final String name, desc; public final int ox, oz, w, d, tier; public final char door; public final long cost;
        Sec(String name, int ox, int oz, int w, int d, char door, int tier, long cost, String desc) {
            this.name = name; this.ox = ox; this.oz = oz; this.w = w; this.d = d; this.door = door; this.tier = tier; this.cost = cost; this.desc = desc;
        }
    }

    public static final Sec[] SECS = {
        new Sec("Блок Класса-D", -38, -12, 23, 23, 'E', 1, 60_000, "Большой жилой блок: камеры, столовая, душевые, медпункт, прогулочная зона и пост охраны."),
        new Sec("Исследовательский", 21, -12, 17, 17, 'W', 2, 150_000, "+25% очков исследований и денег с опытов."),
        new Sec("Содержание I", -38, 14, 19, 15, 'E', 1, 120_000, "6 камер для аномалий."),
        new Sec("Содержание II", -9, 14, 19, 15, 'W', 3, 400_000, "Ещё 6 камер."),
        new Sec("Содержание III", 20, 14, 19, 15, 'W', 5, 900_000, "Ещё 6 камер."),
        new Sec("Пост охраны", -38, -36, 17, 15, 'E', 2, 100_000, "+4 охранника на базе."),
        new Sec("База МОГ", 21, -36, 17, 15, 'W', 4, 350_000, "Открывает найм отрядов МОГ."),
        new Sec("Электростанция", -18, -12, 11, 11, 'S', 3, 300_000, "+15% к доходу."),
        new Sec("Медблок", 8, -12, 11, 11, 'S', 3, 250_000, "-8% смертности Класса-D в опытах."),
    };

    private static final int F = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;
    private static final BlockState AIR = Blocks.AIR.getDefaultState();

    record Pal(BlockState wall, BlockState floor, BlockState roof, BlockState trim) { }

    static Pal pal(int style) {
        return switch (Math.floorMod(style, 4)) {
            case 1 -> new Pal(Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState(), Blocks.BLACKSTONE.getDefaultState(), Blocks.POLISHED_BLACKSTONE.getDefaultState(), Blocks.GRAY_CONCRETE.getDefaultState());
            case 2 -> new Pal(Blocks.WHITE_CONCRETE.getDefaultState(), Blocks.LIGHT_GRAY_CONCRETE.getDefaultState(), Blocks.WHITE_CONCRETE.getDefaultState(), Blocks.GRAY_CONCRETE.getDefaultState());
            case 3 -> new Pal(Blocks.GRAY_CONCRETE.getDefaultState(), Blocks.BLACK_CONCRETE.getDefaultState(), Blocks.RED_CONCRETE.getDefaultState(), Blocks.RED_CONCRETE.getDefaultState());
            default -> new Pal(ModBlocks.REINFORCED_CONCRETE.getDefaultState(), ModBlocks.STEEL_PLATE.getDefaultState(), ModBlocks.REINFORCED_CONCRETE.getDefaultState(), ModBlocks.STEEL_PLATE.getDefaultState());
        };
    }

    // ---------- утилиты ----------
    static void set(ServerWorld w, BlockPos o, int x, int y, int z, BlockState s) {
        w.setBlockState(o.add(x, y, z), s, F);
    }

    static void fill(ServerWorld w, BlockPos o, int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    w.setBlockState(o.add(x, y, z), s, F);
    }

    /** Создаёт подземный уровень: пол, выемку, перекрытие и входной шахтный узел. Поверхность не срезается. */
    public static void level(ServerWorld w, BlockPos o) {
        BlockState stone = Blocks.DEEPSLATE_BRICKS.getDefaultState();
        BlockState floor = Blocks.REINFORCED_DEEPSLATE.getDefaultState();
        fill(w, o, -44, -3, -44, 44, -1, 44, stone);
        fill(w, o, -44, 0, -44, 44, 0, 44, floor);
        fill(w, o, -43, 1, -43, 43, 10, 43, AIR);
        fill(w, o, -44, 11, -44, 44, 11, 44, Blocks.DEEPSLATE_TILES.getDefaultState());
        // Входной вертикальный шахтный коридор с защищённым люком наверху.
        fill(w, o, -3, 1, 40, 3, 11, 44, AIR);
        fill(w, o, -4, 1, 40, -4, 10, 44, Blocks.IRON_BLOCK.getDefaultState());
        fill(w, o, 4, 1, 40, 4, 10, 44, Blocks.IRON_BLOCK.getDefaultState());
        fill(w, o, -3, 11, 40, 3, 11, 44, Blocks.IRON_BLOCK.getDefaultState());
        fill(w, o, -2, 12, 41, 2, 12, 43, Blocks.IRON_TRAPDOOR.getDefaultState());
        // Лестничный подъём из подземного вестибюля к наземному КПП.
        fill(w, o, 0, 1, 42, 0, 11, 42, Blocks.SCAFFOLDING.getDefaultState());
    }

    // ---------- здание-коробка ----------
    static void building(ServerWorld w, BlockPos o, int x1, int z1, int x2, int z2, int h, char door, Pal p) {
        fill(w, o, x1, 0, z1, x2, 0, z2, p.floor);
        fill(w, o, x1, 1, z1, x2, h, z2, AIR);
        fill(w, o, x1, 1, z1, x2, h, z1, p.wall); fill(w, o, x1, 1, z2, x2, h, z2, p.wall);
        fill(w, o, x1, 1, z1, x1, h, z2, p.wall); fill(w, o, x2, 1, z1, x2, h, z2, p.wall);
        fill(w, o, x1, h + 1, z1, x2, h + 1, z2, p.roof);
        BlockState glass = Blocks.GLASS.getDefaultState();
        for (int x = x1 + 2; x <= x2 - 2; x += 4) { set(w, o, x, 3, z1, glass); set(w, o, x, 3, z2, glass); }
        for (int z = z1 + 2; z <= z2 - 2; z += 4) { set(w, o, x1, 3, z, glass); set(w, o, x2, 3, z, glass); }
        BlockState lamp = ModBlocks.INDUSTRIAL_LIGHT.getDefaultState();
        for (int x = x1 + 3; x <= x2 - 3; x += 5) for (int z = z1 + 3; z <= z2 - 3; z += 5) set(w, o, x, h, z, lamp);
        int cx = (x1 + x2) / 2, cz = (z1 + z2) / 2;
        switch (door) {
            case 'S' -> fill(w, o, cx - 1, 1, z2, cx + 1, 3, z2, AIR);
            case 'N' -> fill(w, o, cx - 1, 1, z1, cx + 1, 3, z1, AIR);
            case 'E' -> fill(w, o, x2, 1, cz - 1, x2, 3, cz + 1, AIR);
            default -> fill(w, o, x1, 1, cz - 1, x1, 3, cz + 1, AIR);
        }
    }

    // ---------- сектора ----------
    public static void buildSector(ServerWorld w, BlockPos o, int idx, int style) {
        Pal p = pal(style); Sec s = SECS[idx];
        int x1 = s.ox, z1 = s.oz, x2 = s.ox + s.w - 1, z2 = s.oz + s.d - 1;
        BlockState bars = Blocks.IRON_BARS.getDefaultState();
        if (idx == 2 || idx == 3 || idx == 4) { containment(w, o, s, p); return; }
        building(w, o, x1, z1, x2, z2, 5, s.door, p);
        switch (idx) {
            case 0 -> {
                fill(w, o, x1 + 10, 1, z1 + 1, x1 + 12, 3, z2 - 1, p.floor);
                fill(w, o, x1 + 9, 1, z1 + 1, x1 + 9, 3, z2 - 1, bars);
                fill(w, o, x1 + 13, 1, z1 + 1, x1 + 13, 3, z2 - 1, bars);
                for (int side = 0; side < 2; side++) for (int row = 0; row < 2; row++) {
                    int ax = side == 0 ? x1 + 1 : x1 + 15, az = z1 + 2 + row * 9;
                    fill(w, o, ax, 1, az, ax + 6, 1, az + 6, Blocks.GRAY_CONCRETE.getDefaultState());
                    fill(w, o, ax, 1, az + 6, ax + 6, 3, az + 6, bars);
                    fill(w, o, ax, 1, az, ax, 3, az + 6, bars);
                    fill(w, o, ax + 6, 1, az, ax + 6, 3, az + 6, bars);
                    fill(w, o, ax + 6, 1, az + 2, ax + 6, 2, az + 3, AIR);
                    fill(w, o, side == 0 ? x1 + 9 : x1 + 13, 1, az + 2, side == 0 ? x1 + 9 : x1 + 13, 2, az + 3, AIR);
                    fill(w, o, ax + 2, 1, az + 2, ax + 4, 1, az + 3, Blocks.WHITE_CARPET.getDefaultState());
                    set(w, o, ax + 1, 1, az + 1, Blocks.BARREL.getDefaultState());
                    set(w, o, ax + 5, 1, az + 1, Blocks.BARREL.getDefaultState());
                }
                fill(w, o, x1 + 3, 1, z1 + 1, x1 + 8, 1, z1 + 4, Blocks.SMOOTH_STONE.getDefaultState());
                for (int x = x1 + 3; x <= x1 + 8; x += 2) set(w, o, x, 1, z1 + 2, Blocks.BARREL.getDefaultState());
                set(w, o, x2 - 2, 1, z1 + 2, Blocks.SMOKER.getDefaultState());
                set(w, o, x2 - 3, 1, z1 + 2, Blocks.CAULDRON.getDefaultState());
                for (int x = x1 + 3; x <= x1 + 7; x += 2) {
                    set(w, o, x, 1, z2 - 4, Blocks.CAULDRON.getDefaultState());
                    set(w, o, x, 2, z2 - 4, Blocks.IRON_TRAPDOOR.getDefaultState());
                }
                fill(w, o, x1 + 2, 1, z2 - 2, x1 + 8, 2, z2 - 2, Blocks.GLASS.getDefaultState());
                set(w, o, x2 - 3, 1, z2 - 3, Blocks.BREWING_STAND.getDefaultState());
                set(w, o, x2 - 2, 1, z2 - 3, Blocks.WHITE_WOOL.getDefaultState());
                set(w, o, x1 + 11, 1, z1 + 2, ModBlocks.SECURITY_CAMERA.getDefaultState());
                set(w, o, x1 + 11, 1, z2 - 2, ModBlocks.RESEARCH_TERMINAL.getDefaultState());
                fill(w, o, x1 + 10, 4, z1 + 1, x1 + 12, 4, z1 + 1, Blocks.GLASS.getDefaultState());
                fill(w, o, x1 + 2, 0, z1 + 18, x2 - 2, 0, z2 - 2, Blocks.MOSS_BLOCK.getDefaultState());
                fill(w, o, x1 + 2, 1, z1 + 18, x2 - 2, 1, z1 + 18, Blocks.IRON_BARS.getDefaultState());
                for (int x = x1 + 3; x < x2 - 2; x += 4) set(w, o, x, 1, z2 - 4, Blocks.STONE_BRICK_STAIRS.getDefaultState());
                set(w, o, x1 + 11, 1, z2 - 3, Blocks.LANTERN.getDefaultState());
            }
            case 1 -> {
                for (int x = x1 + 3; x < x2 - 1; x += 3) set(w, o, x, 1, z1 + 1, ModBlocks.RESEARCH_TERMINAL.getDefaultState());
                fill(w, o, x1 + 1, 1, z2 - 1, x2 - 1, 2, z2 - 1, Blocks.BOOKSHELF.getDefaultState());
                fill(w, o, x1 + 4, 1, z1 + 6, x2 - 4, 2, z1 + 6, Blocks.GLASS.getDefaultState());
            }
            case 5 -> {
                fill(w, o, x1 + 1, 1, z1 + 1, x2 - 1, 1, z1 + 1, Blocks.BARREL.getDefaultState());
                for (int x = x1 + 2; x < x2; x += 3) set(w, o, x, 1, z2 - 2, Blocks.RED_CARPET.getDefaultState());
            }
            case 6 -> {
                fill(w, o, x1 + 1, 0, z1 + 6, x2 - 1, 0, z1 + 6, Blocks.RED_CONCRETE.getDefaultState());
                for (int x = x1 + 2; x < x2; x += 3) set(w, o, x, 1, z1 + 1, Blocks.IRON_BLOCK.getDefaultState());
                set(w, o, x1 + 3, 1, z2 - 1, Blocks.GRINDSTONE.getDefaultState());
            }
            case 7 -> {
                fill(w, o, x1 + 2, 1, z1 + 2, x2 - 2, 2, z1 + 3, Blocks.COPPER_BLOCK.getDefaultState());
                fill(w, o, x1 + 2, 1, z1 + 5, x2 - 2, 1, z1 + 6, Blocks.REDSTONE_BLOCK.getDefaultState());
            }
            case 8 -> {
                fill(w, o, x1 + 4, 0, z1 + 1, x1 + 6, 0, z2 - 1, Blocks.RED_CONCRETE.getDefaultState());
                fill(w, o, x1 + 1, 0, z1 + 4, x2 - 1, 0, z1 + 6, Blocks.RED_CONCRETE.getDefaultState());
            }
            default -> { }
        }
    }

    private static void observationRoom(ServerWorld w, BlockPos o, int cx, int cz, Pal p) {
        fill(w, o, cx - 2, 6, cz - 2, cx + 2, 6, cz + 2, Blocks.GLASS.getDefaultState());
        fill(w, o, cx - 2, 7, cz - 2, cx + 2, 9, cz + 2, AIR);
        fill(w, o, cx - 2, 7, cz - 2, cx + 2, 9, cz - 2, Blocks.GLASS.getDefaultState());
        fill(w, o, cx - 2, 7, cz + 2, cx + 2, 9, cz + 2, Blocks.GLASS.getDefaultState());
        fill(w, o, cx - 2, 7, cz - 2, cx - 2, 9, cz + 2, Blocks.GLASS.getDefaultState());
        fill(w, o, cx + 2, 7, cz - 2, cx + 2, 9, cz + 2, Blocks.GLASS.getDefaultState());
        fill(w, o, cx - 2, 10, cz - 2, cx + 2, 10, cz + 2, p.roof);
        // Подъём по шахте сбоку, не перекрывая смотровое окно.
        fill(w, o, cx + 1, 1, cz + 1, cx + 1, 9, cz + 1, Blocks.SCAFFOLDING.getDefaultState());
        set(w, o, cx, 7, cz, ModBlocks.CONTAINMENT_CELL.getDefaultState());
        set(w, o, cx, 8, cz - 1, ModBlocks.SECURITY_CAMERA.getDefaultState());
        set(w, o, cx - 1, 8, cz, Blocks.LECTERN.getDefaultState());
    }

    private static void ironDoor(ServerWorld w, BlockPos o, int x, int y, int z, Direction facing) {
        BlockState lower = Blocks.IRON_DOOR.getDefaultState()
                .with(DoorBlock.FACING, facing).with(DoorBlock.HALF, DoubleBlockHalf.LOWER);
        BlockState upper = lower.with(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        set(w, o, x, y, z, lower);
        set(w, o, x, y + 1, z, upper);
    }

    private static void containment(ServerWorld w, BlockPos o, Sec s, Pal p) {
        int ox = s.ox, oz = s.oz;
        building(w, o, ox, oz, ox + 18, oz + 14, 5, s.door, p);
        BlockState bars = Blocks.IRON_BARS.getDefaultState();
        fill(w, o, ox + 1, 1, oz + 5, ox + 17, 5, oz + 5, bars);
        fill(w, o, ox + 1, 1, oz + 9, ox + 17, 5, oz + 9, bars);
        for (int c = 0; c < 4; c++) {
            fill(w, o, ox + 6 * c, 1, oz, ox + 6 * c, 5, oz + 5, p.wall);
            fill(w, o, ox + 6 * c, 1, oz + 9, ox + 6 * c, 5, oz + 14, p.wall);
        }
        for (int c = 0; c < 3; c++) {
            int cx = ox + 3 + 6 * c;
            fill(w, o, ox + 1 + 6 * c, 0, oz + 4, ox + 4 + 6 * c, 0, oz + 4, ModBlocks.HAZARD_STRIPES.getDefaultState());
            fill(w, o, ox + 1 + 6 * c, 0, oz + 10, ox + 4 + 6 * c, 0, oz + 10, ModBlocks.HAZARD_STRIPES.getDefaultState());
            // Камера наблюдения и отдельный пульт управления для каждой камеры SCP.
            set(w, o, cx, 4, oz + 1, ModBlocks.SECURITY_CAMERA.getDefaultState());
            set(w, o, cx, 4, oz + 13, ModBlocks.SECURITY_CAMERA.getDefaultState());
            set(w, o, cx - 1, 1, oz + 7, ModBlocks.CONTAINMENT_CELL.getDefaultState());
            set(w, o, cx + 1, 1, oz + 7, ModBlocks.CONTAINMENT_CELL.getDefaultState());
            // Две гермодвери образуют шлюз между коридором и камерой.
            fill(w, o, cx, 1, oz + 3, cx, 2, oz + 5, AIR);
            ironDoor(w, o, cx, 1, oz + 3, Direction.NORTH);
            ironDoor(w, o, cx, 1, oz + 5, Direction.NORTH);
            fill(w, o, cx, 1, oz + 9, cx, 2, oz + 11, AIR);
            ironDoor(w, o, cx, 1, oz + 9, Direction.SOUTH);
            ironDoor(w, o, cx, 1, oz + 11, Direction.SOUTH);
            // Застеклённая наблюдательная ниша в задней части камеры.
            fill(w, o, cx - 2, 1, oz + 2, cx + 2, 4, oz + 2, Blocks.GLASS.getDefaultState());
            fill(w, o, cx - 2, 1, oz + 12, cx + 2, 4, oz + 12, Blocks.GLASS.getDefaultState());
            // Отдельная стеклянная комната наблюдения над каждой камерой.
            observationRoom(w, o, cx, oz + 3, p);
            observationRoom(w, o, cx, oz + 12, p);
        }
    }

    /** Индекс сектора содержания (2..4) и номер камеры 0..5 по глобальному индексу камеры 0..17. */
    public static Vec3d cellCenter(BlockPos o, int cell) {
        Sec s = SECS[2 + cell / 6]; int i = cell % 6, c = i % 3; boolean south = i >= 3;
        return new Vec3d(o.getX() + s.ox + 3 + 6 * c + 0.0 + 0.0, o.getY() + 1, o.getZ() + s.oz + (south ? 12.0 : 3.0));
    }

    public static BlockPos cameraPos(BlockPos o, int cell) {
        Sec s = SECS[2 + cell / 6]; int i = cell % 6, c = i % 3; boolean south = i >= 3;
        return o.add(s.ox + 3 + 6 * c, 4, s.oz + (south ? 13 : 1));
    }

    /** Физически блокирует входы в построенные сектора во время протокола изоляции. */
    public static void lockdown(ServerWorld w, BlockPos o, boolean active) {
        BlockState gate = active ? Blocks.IRON_BLOCK.getDefaultState() : AIR;
        for (int i = 0; i < SECS.length; i++) {
            Sec sec = SECS[i];
            int x1 = sec.ox, z1 = sec.oz, x2 = sec.ox + sec.w - 1, z2 = sec.oz + sec.d - 1;
            int cx = (x1 + x2) / 2, cz = (z1 + z2) / 2;
            switch (sec.door) {
                case 'S' -> fill(w, o, cx - 1, 1, z2, cx + 1, 3, z2, gate);
                case 'N' -> fill(w, o, cx - 1, 1, z1, cx + 1, 3, z1, gate);
                case 'E' -> fill(w, o, x2, 1, cz - 1, x2, 3, cz + 1, gate);
                default -> fill(w, o, x1, 1, cz - 1, x1, 3, cz + 1, gate);
            }
        }
        // Красный аварийный маяк над главным узлом.
        BlockState alarm = active ? Blocks.REDSTONE_LAMP.getDefaultState() : AIR;
        fill(w, o, -1, 5, -35, 1, 5, -35, alarm);
    }

    /** Временная ограждённая стройплощадка с визуальными этапами работ. */
    public static void constructionSite(ServerWorld w, BlockPos o, int idx, int stage) {
        Sec s = SECS[idx]; int x1 = s.ox, z1 = s.oz, x2 = s.ox + s.w - 1, z2 = s.oz + s.d - 1;
        BlockState fence = Blocks.IRON_BARS.getDefaultState();
        fill(w, o, x1 - 1, 1, z1 - 1, x2 + 1, 2, z1 - 1, fence);
        fill(w, o, x1 - 1, 1, z2 + 1, x2 + 1, 2, z2 + 1, fence);
        fill(w, o, x1 - 1, 1, z1, x1 - 1, 2, z2, fence);
        fill(w, o, x2 + 1, 1, z1, x2 + 1, 2, z2, fence);
        int gateX = (x1 + x2) / 2;
        fill(w, o, gateX - 1, 1, z2 + 1, gateX + 1, 2, z2 + 1, AIR);
        BlockState scaffold = Blocks.SCAFFOLDING.getDefaultState();
        int h = Math.min(5, 1 + stage);
        for (int x : new int[]{x1 + 1, x2 - 1}) for (int z : new int[]{z1 + 1, z2 - 1})
            fill(w, o, x, 1, z, x, h, z, scaffold);
        if (stage >= 2) fill(w, o, x1 + 2, 0, z1 + 2, x2 - 2, 0, z2 - 2, Blocks.COBBLESTONE.getDefaultState());
        if (stage >= 3) fill(w, o, x1 + 1, 5, z1 + 1, x2 - 1, 5, z2 - 1, scaffold);
    }

    public static void clearConstructionSite(ServerWorld w, BlockPos o, int idx) {
        Sec s = SECS[idx]; int x1 = s.ox, z1 = s.oz, x2 = s.ox + s.w - 1, z2 = s.oz + s.d - 1;
        fill(w, o, x1 - 1, 1, z1 - 1, x2 + 1, 2, z1 - 1, AIR);
        fill(w, o, x1 - 1, 1, z2 + 1, x2 + 1, 2, z2 + 1, AIR);
        fill(w, o, x1 - 1, 1, z1, x1 - 1, 2, z2, AIR);
        fill(w, o, x2 + 1, 1, z1, x2 + 1, 2, z2, AIR);
    }

    /** Управляет обеими створками шлюза конкретной камеры. */
    public static void cellDoors(ServerWorld w, BlockPos o, int cell, boolean open) {
        Sec s = SECS[2 + cell / 6]; int i = cell % 6, c = i % 3; boolean south = i >= 3;
        int cx = s.ox + 3 + 6 * c;
        int[] zs = south ? new int[]{s.oz + 9, s.oz + 11} : new int[]{s.oz + 3, s.oz + 5};
        for (int z : zs) {
            if (open) fill(w, o, cx, 1, z, cx, 2, z, AIR);
            else ironDoor(w, o, cx, 1, z, south ? Direction.SOUTH : Direction.NORTH);
        }
    }

    // ---------- вся база ----------
    public static void base(ServerWorld w, BlockPos o, int style, int wallLevel) {
        Pal p = pal(style);
        BlockState hazard = ModBlocks.HAZARD_STRIPES.getDefaultState(), steel = ModBlocks.STEEL_PLATE.getDefaultState();
        fill(w, o, -40, 0, -40, 40, 0, 40, p.floor);
        fill(w, o, -1, 0, -19, 1, 0, 42, steel);
        int H = 4 + 2 * wallLevel;
        // периметр
        fill(w, o, -40, 1, -40, 40, H, -40, p.wall); fill(w, o, -40, 1, 40, 40, H, 40, p.wall);
        fill(w, o, -40, 1, -40, -40, H, 40, p.wall); fill(w, o, 40, 1, -40, 40, H, 40, p.wall);
        for (int i = -40; i <= 40; i += 8) {
            set(w, o, i, H + 1, -40, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState()); set(w, o, i, H + 1, 40, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState());
            set(w, o, -40, H + 1, i, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState()); set(w, o, 40, H + 1, i, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState());
        }
        // ворота (юг)
        fill(w, o, -3, 1, 40, 3, 5, 40, AIR);
        fill(w, o, -4, 1, 40, -4, 6, 40, hazard); fill(w, o, 4, 1, 40, 4, 6, 40, hazard); fill(w, o, -4, 6, 40, 4, 6, 40, hazard);
        fill(w, o, -3, 0, 38, 3, 0, 42, hazard);
        fill(w, o, -1, 0, 38, 1, 0, 42, steel);
        // вышки
        for (int sx : new int[]{-38, 38}) for (int sz : new int[]{-38, 38}) {
            for (int dx : new int[]{-2, 2}) for (int dz : new int[]{-2, 2}) fill(w, o, sx + dx, 1, sz + dz, sx + dx, 7, sz + dz, p.wall);
            fill(w, o, sx - 2, 7, sz - 2, sx + 2, 7, sz + 2, p.trim);
            for (int d = -2; d <= 2; d++) {
                set(w, o, sx + d, 8, sz - 2, Blocks.IRON_BARS.getDefaultState()); set(w, o, sx + d, 8, sz + 2, Blocks.IRON_BARS.getDefaultState());
                set(w, o, sx - 2, 8, sz + d, Blocks.IRON_BARS.getDefaultState()); set(w, o, sx + 2, 8, sz + d, Blocks.IRON_BARS.getDefaultState());
            }
            set(w, o, sx, 8, sz, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState());
            fill(w, o, sx, 1, sz, sx, 6, sz, AIR);
        }
        // Наземный периметр маскировки и обороны: ограждение, КПП, прожекторы и сторожевые посты.
        int surface = 12;
        BlockState fence = Blocks.IRON_BARS.getDefaultState();
        fill(w, o, -44, surface, -44, 44, surface + 1, -44, p.wall);
        fill(w, o, -44, surface, 44, -4, surface + 1, 44, p.wall);
        fill(w, o, 4, surface, 44, 44, surface + 1, 44, p.wall);
        fill(w, o, -44, surface, -44, -44, surface + 1, 44, p.wall);
        fill(w, o, 44, surface, -44, 44, surface + 1, 44, p.wall);
        fill(w, o, -3, surface, 44, 3, surface, 44, Blocks.IRON_BLOCK.getDefaultState());
        for (int i = -44; i <= 44; i += 8) {
            fill(w, o, i, surface + 2, -44, i, surface + 5, -44, fence);
            fill(w, o, i, surface + 2, 44, i, surface + 5, 44, fence);
            fill(w, o, -44, surface + 2, i, -44, surface + 5, i, fence);
            fill(w, o, 44, surface + 2, i, 44, surface + 5, i, fence);
            set(w, o, i, surface + 6, -44, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState());
            set(w, o, i, surface + 6, 44, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState());
        }
        // Наземная будка КПП и две наблюдательные позиции.
        fill(w, o, -7, surface, 12, 7, surface, 20, p.floor);
        fill(w, o, -7, surface + 1, 12, 7, surface + 4, 20, AIR);
        fill(w, o, -7, surface + 1, 12, 7, surface + 4, 12, p.wall);
        fill(w, o, -7, surface + 1, 20, 7, surface + 4, 20, p.wall);
        fill(w, o, -7, surface + 1, 12, -7, surface + 4, 20, p.wall);
        fill(w, o, 7, surface + 1, 12, 7, surface + 4, 20, p.wall);
        fill(w, o, -7, surface + 5, 12, 7, surface + 5, 20, p.roof);
        fill(w, o, -2, surface + 1, 20, 2, surface + 3, 20, AIR);
        set(w, o, 0, surface + 1, 16, ModBlocks.SECURITY_CAMERA.getDefaultState());
        for (int tx : new int[]{-36, 36}) {
            fill(w, o, tx - 2, surface, -36, tx + 2, surface + 5, -32, p.wall);
            fill(w, o, tx - 1, surface + 6, -35, tx + 1, surface + 6, -33, p.trim);
            set(w, o, tx, surface + 7, -34, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState());
        }
        // Коридорная сеть связывает центральный узел с каждым сектором.
        fill(w, o, -2, 0, -19, 2, 0, 42, p.floor);
        fill(w, o, -2, 1, -19, -2, 3, 42, p.wall);
        fill(w, o, 2, 1, -19, 2, 3, 42, p.wall);
        for (int z : new int[]{-30, -12, 14, 30}) {
            fill(w, o, -38, 0, z, -2, 0, z + 2, p.floor);
            fill(w, o, 2, 0, z, 38, 0, z + 2, p.floor);
        }
        // Дополнительный защищённый коридор от центральной галереи к жилому блоку Класса-D.
        fill(w, o, -16, 0, -2, -2, 0, 0, p.floor);
        fill(w, o, -16, 1, -2, -2, 3, -2, p.wall);
        fill(w, o, -16, 1, 0, -2, 3, 0, p.wall);
        // штаб
        building(w, o, -9, -36, 9, -20, 5, 'S', p);
        set(w, o, 0, 1, -35, ModBlocks.DIRECTOR_CONSOLE.getDefaultState());
        set(w, o, -4, 1, -35, ModBlocks.RESEARCH_TERMINAL.getDefaultState());
        set(w, o, 4, 1, -35, ModBlocks.CONTAINMENT_CELL.getDefaultState());
        fill(w, o, -6, 0, -33, 6, 0, -31, Blocks.RED_CARPET.getDefaultState());
        // вертолётная площадка
        fill(w, o, -5, 0, -5, 5, 0, 5, Blocks.BLACK_CONCRETE.getDefaultState());
        for (int i = -5; i <= 5; i++) { set(w, o, i, 0, -5, hazard); set(w, o, i, 0, 5, hazard); set(w, o, -5, 0, i, hazard); set(w, o, 5, 0, i, hazard); }
        fill(w, o, -2, 0, -3, -2, 0, 3, Blocks.WHITE_CONCRETE.getDefaultState());
        fill(w, o, 2, 0, -3, 2, 0, 3, Blocks.WHITE_CONCRETE.getDefaultState());
        fill(w, o, -2, 0, 0, 2, 0, 0, Blocks.WHITE_CONCRETE.getDefaultState());
    }
}
