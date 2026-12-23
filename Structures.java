package dev.scp.tycoon;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LadderBlock;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Подземный Фонд. o — поверхность (верхний блок земли), u = o вниз на DEPTH — пол подземного уровня.
 * Все координаты секторов относительны u.
 */
public final class Structures {
    public static final int DEPTH = 20;

    public static final class Sec {
        public final String name, desc; public final int ox, oz, w, d, tier; public final char door; public final long cost;
        Sec(String name, int ox, int oz, int w, int d, char door, int tier, long cost, String desc) {
            this.name = name; this.ox = ox; this.oz = oz; this.w = w; this.d = d; this.door = door; this.tier = tier; this.cost = cost; this.desc = desc;
        }
    }

    public static final Sec[] SECS = {
        new Sec("Блок Класса-D", -60, -17, 35, 23, 'E', 1, 60_000, "Огромный блок для Класса-D: камеры, двор, наблюдение. (LCZ)"),
        new Sec("Лаборатории", 26, -17, 35, 23, 'W', 2, 150_000, "+25% очков исследований и денег с опытов."),
        new Sec("Содержание I (LCZ)", -26, 6, 19, 29, 'E', 1, 120_000, "Лёгкая зона: 6 камер, кабинеты и два шлюза у каждой."),
        new Sec("Содержание II (LCZ)", 8, 6, 19, 29, 'W', 3, 400_000, "Лёгкая зона: ещё 6 камер."),
        new Sec("Содержание III (HCZ)", -26, 38, 19, 29, 'E', 5, 900_000, "Тяжёлая зона: 6 камер для опасных объектов."),
        new Sec("Казармы охраны", -60, -44, 17, 17, 'E', 2, 100_000, "+4 охранника на базе."),
        new Sec("База МОГ", 44, -44, 17, 17, 'W', 4, 350_000, "Открывает найм отрядов МОГ."),
        new Sec("Генераторная", -20, -32, 11, 11, 'S', 3, 300_000, "+15% к доходу, быстрее ликвидация блэкаута."),
        new Sec("Медблок", 10, -32, 11, 11, 'S', 3, 250_000, "-8% смертности Класса-D в опытах."),
        new Sec("Арена боёв (HCZ)", 8, 38, 25, 22, 'W', 4, 500_000, "Бои SCP между собой: данные, деньги, риск."),
    };

    private static final int F = Block.NOTIFY_LISTENERS | Block.FORCE_STATE | Block.SKIP_DROPS;
    private static final BlockState AIR = Blocks.AIR.getDefaultState();
    // подземный зал
    private static final int HX = 62, HZ1 = -46, HZ2 = 38, HH = 8;

    record Pal(BlockState wall, BlockState floor, BlockState roof, BlockState trim) { }

    static Pal pal(int style) {
        return switch (Math.floorMod(style, 4)) {
            case 1 -> new Pal(Blocks.POLISHED_BLACKSTONE_BRICKS.getDefaultState(), Blocks.BLACKSTONE.getDefaultState(), Blocks.POLISHED_BLACKSTONE.getDefaultState(), Blocks.GRAY_CONCRETE.getDefaultState());
            case 2 -> new Pal(Blocks.WHITE_CONCRETE.getDefaultState(), Blocks.LIGHT_GRAY_CONCRETE.getDefaultState(), Blocks.WHITE_CONCRETE.getDefaultState(), Blocks.GRAY_CONCRETE.getDefaultState());
            case 3 -> new Pal(Blocks.GRAY_CONCRETE.getDefaultState(), Blocks.BLACK_CONCRETE.getDefaultState(), Blocks.RED_CONCRETE.getDefaultState(), Blocks.RED_CONCRETE.getDefaultState());
            default -> new Pal(ModBlocks.REINFORCED_CONCRETE.getDefaultState(), ModBlocks.STEEL_PLATE.getDefaultState(), ModBlocks.REINFORCED_CONCRETE.getDefaultState(), ModBlocks.STEEL_PLATE.getDefaultState());
        };
    }

    public static BlockPos under(BlockPos o) { return o.down(DEPTH); }

    // ---------- утилиты ----------
    static void set(ServerWorld w, BlockPos o, int x, int y, int z, BlockState s) { w.setBlockState(o.add(x, y, z), s, F); }

    static void fill(ServerWorld w, BlockPos o, int x1, int y1, int z1, int x2, int y2, int z2, BlockState s) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    w.setBlockState(o.add(x, y, z), s, F);
    }

    // ---------- поверхность ----------
    public static void levelSurface(ServerWorld w, BlockPos o) {
        BlockState dirt = Blocks.DIRT.getDefaultState(), stone = Blocks.STONE.getDefaultState(), grass = Blocks.GRASS_BLOCK.getDefaultState();
        for (int x = -28; x <= 28; x++)
            for (int z = -28; z <= 28; z++) {
                for (int y = -5; y < 0; y++) w.setBlockState(o.add(x, y, z), y < -2 ? stone : dirt, F);
                w.setBlockState(o.add(x, 0, z), grass, F);
                for (int y = 1; y <= 14; y++) { BlockPos p = o.add(x, y, z); if (!w.getBlockState(p).isAir()) w.setBlockState(p, AIR, F); }
            }
    }

    /** КПП, забор, вышки, вертолётная площадка и здание лифта. */
    public static void surface(ServerWorld w, BlockPos o, int style) {
        Pal p = pal(style);
        BlockState bars = Blocks.IRON_BARS.getDefaultState(), hazard = ModBlocks.HAZARD_STRIPES.getDefaultState(), steel = ModBlocks.STEEL_PLATE.getDefaultState();
        fill(w, o, -24, 0, -24, 24, 0, 24, p.floor);
        // забор с бетонными столбами
        for (int i = -24; i <= 24; i++) {
            for (int[] e : new int[][]{{i, -24}, {i, 24}, {-24, i}, {24, i}}) {
                boolean post = (i % 4 == 0);
                fill(w, o, e[0], 1, e[1], e[0], 4, e[1], post ? p.wall : bars);
            }
        }
        fill(w, o, -24, 5, -24, 24, 5, -24, p.trim); fill(w, o, -24, 5, 24, 24, 5, 24, p.trim);
        fill(w, o, -24, 5, -24, -24, 5, 24, p.trim); fill(w, o, 24, 5, -24, 24, 5, 24, p.trim);
        // ворота КПП (юг)
        fill(w, o, -3, 1, 24, 3, 5, 24, AIR);
        fill(w, o, -4, 1, 24, -4, 6, 24, hazard); fill(w, o, 4, 1, 24, 4, 6, 24, hazard); fill(w, o, -4, 6, 24, 4, 6, 24, hazard);
        fill(w, o, -3, 0, 22, 3, 0, 26, hazard); fill(w, o, -1, 0, 22, 1, 0, 26, steel);
        building(w, o, -12, 18, -7, 23, 4, 'N', p);                  // будка охраны слева
        building(w, o, 7, 18, 12, 23, 4, 'N', p);                    // будка охраны справа
        // вышки
        for (int sx : new int[]{-21, 21}) for (int sz : new int[]{-21, 21}) {
            for (int dx : new int[]{-2, 2}) for (int dz : new int[]{-2, 2}) fill(w, o, sx + dx, 1, sz + dz, sx + dx, 8, sz + dz, p.wall);
            fill(w, o, sx - 2, 8, sz - 2, sx + 2, 8, sz + 2, p.trim);
            for (int d = -2; d <= 2; d++) { set(w, o, sx + d, 9, sz - 2, bars); set(w, o, sx + d, 9, sz + 2, bars); set(w, o, sx - 2, 9, sz + d, bars); set(w, o, sx + 2, 9, sz + d, bars); }
            set(w, o, sx, 9, sz, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState());
        }
        // вертолётная площадка
        fill(w, o, -5, 0, 0, 5, 0, 10, Blocks.BLACK_CONCRETE.getDefaultState());
        for (int i = -5; i <= 5; i++) { set(w, o, i, 0, 0, hazard); set(w, o, i, 0, 10, hazard); }
        for (int i = 0; i <= 10; i++) { set(w, o, -5, 0, i, hazard); set(w, o, 5, 0, i, hazard); }
        fill(w, o, -2, 0, 2, -2, 0, 8, Blocks.WHITE_CONCRETE.getDefaultState()); fill(w, o, 2, 0, 2, 2, 0, 8, Blocks.WHITE_CONCRETE.getDefaultState());
        fill(w, o, -2, 0, 5, 2, 0, 5, Blocks.WHITE_CONCRETE.getDefaultState());
        // «заброшенный склад» — легенда прикрытия + здание лифта
        building(w, o, -4, -14, 4, -8, 4, 'S', p);
        set(w, o, 0, 0, -11, ModBlocks.LIFT.getDefaultState());
        shaft(w, o);
    }

    /** Лестничная шахта вниз (резерв, если лифт недоступен). */
    private static void shaft(ServerWorld w, BlockPos o) {
        BlockPos u = under(o);
        int top = o.getY(), bot = u.getY() + 1;
        for (int y = bot; y <= top; y++) {
            w.setBlockState(new BlockPos(o.getX() + 3, y, o.getZ() - 13), Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.SOUTH), F);
            w.setBlockState(new BlockPos(o.getX() + 3, y, o.getZ() - 14), ModBlocks.REINFORCED_CONCRETE.getDefaultState(), F);
        }
        for (int y = u.getY() + 7; y < top; y++) for (int dx = 2; dx <= 4; dx++) if (dx != 3 || true) {
            if (dx == 3) continue;
            w.setBlockState(new BlockPos(o.getX() + dx, y, o.getZ() - 13), ModBlocks.REINFORCED_CONCRETE.getDefaultState(), F);
        }
    }

    // ---------- подземный уровень: сеть коридоров (как в настоящих комплексах: EZ → LCZ → HCZ) ----------
    private static final int[][] CORR = {
        {-3, -25, 3, -15}, {-3, -7, 3, 54},
        {-25, -7, -4, -5}, {4, -7, 25, -5},
        {-16, -21, -14, -8}, {14, -21, 16, -8},
        {-43, -37, -23, -35}, {-23, -34, -21, -8},
        {23, -37, 43, -35}, {21, -34, 23, -8},
        {-7, 19, -4, 21}, {4, 19, 7, 21}, {-7, 51, -4, 53}, {4, 47, 7, 49},
    };

    /** Прокладывает коридоры в породе. Неиспользованные участки остаются скалой — это территория для расширения. */
    public static void carve(ServerWorld w, BlockPos u, int style) {
        Pal p = pal(style);
        for (int[] r : CORR) fill(w, u, r[0] - 1, 0, r[1] - 1, r[2] + 1, 7, r[3] + 1, p.wall);
        for (int[] r : CORR) {
            fill(w, u, r[0], 1, r[1], r[2], 6, r[3], AIR);
            fill(w, u, r[0], 0, r[1], r[2], 0, r[3], p.floor);
            fill(w, u, r[0], 7, r[1], r[2], 7, r[3], p.roof);
        }
    }

    private static BlockState zoneStripe(int cz) {
        if (cz < -14) return Blocks.BLUE_CONCRETE.getDefaultState();          // EZ: административная зона
        if (cz < 17) return Blocks.LIGHT_BLUE_CONCRETE.getDefaultState();     // наука и тюрьма
        if (cz < 45) return Blocks.YELLOW_CONCRETE.getDefaultState();         // LCZ: жёлтая «горчичная» полоса
        return Blocks.ORANGE_CONCRETE.getDefaultState();                      // HCZ: оранжевый / янтарный
    }
    private static BlockState zoneLamp(int cz) {
        return cz >= 45 ? Blocks.OCHRE_FROGLIGHT.getDefaultState() : ModBlocks.INDUSTRIAL_LIGHT.getDefaultState();
    }

    private static void decorate(ServerWorld w, BlockPos u, int[] r) {
        int x1 = r[0], z1 = r[1], x2 = r[2], z2 = r[3], cz = (z1 + z2) / 2;
        BlockState stripe = zoneStripe(cz), lamp = zoneLamp(cz);
        boolean alongZ = (z2 - z1) >= (x2 - x1);
        BlockState pipeA = Blocks.COPPER_BLOCK.getDefaultState(), pipeB = Blocks.IRON_BARS.getDefaultState();
        if (alongZ) {
            for (int z = z1 + 1; z <= z2; z += 5) { set(w, u, (x1 + x2) / 2, 6, z, lamp); if (x2 - x1 >= 6) { set(w, u, x1 + 1, 6, z, lamp); set(w, u, x2 - 1, 6, z, lamp); } }
            fill(w, u, x1, 6, z1, x1, 6, z2, pipeA); fill(w, u, x2, 6, z1, x2, 6, z2, pipeB);
            fill(w, u, x1, 0, z1, x1, 0, z2, stripe); fill(w, u, x2, 0, z1, x2, 0, z2, stripe);
        } else {
            for (int x = x1 + 1; x <= x2; x += 5) set(w, u, x, 6, (z1 + z2) / 2, lamp);
            fill(w, u, x1, 6, z1, x2, 6, z1, pipeA); fill(w, u, x1, 6, z2, x2, 6, z2, pipeB);
            fill(w, u, x1, 0, z1, x2, 0, z1, stripe); fill(w, u, x1, 0, z2, x2, 0, z2, stripe);
        }
    }

    /** Пропускной пункт между зонами (арка из жёлто-чёрных блоков). */
    private static void checkpoint(ServerWorld w, BlockPos u, int z) {
        BlockState h = ModBlocks.HAZARD_STRIPES.getDefaultState();
        fill(w, u, -3, 1, z, -3, 5, z, h); fill(w, u, 3, 1, z, 3, 5, z, h); fill(w, u, -3, 6, z, 3, 6, z, h);
        fill(w, u, -2, 0, z, 2, 0, z, h);
    }

    public static void hall(ServerWorld w, BlockPos u, int style) {
        Pal p = pal(style);
        for (int[] r : CORR) decorate(w, u, r);
        checkpoint(w, u, 16); checkpoint(w, u, 44);
        // штаб (командный центр) и мониторная стена
        building(w, u, -9, -44, 9, -26, 6, 'S', p);
        set(w, u, 0, 1, -43, ModBlocks.DIRECTOR_CONSOLE.getDefaultState());
        set(w, u, -4, 1, -43, ModBlocks.RESEARCH_TERMINAL.getDefaultState()); set(w, u, 4, 1, -43, ModBlocks.CONTAINMENT_CELL.getDefaultState());
        for (int x = -7; x <= 7; x += 2) { set(w, u, x, 3, -44, ModBlocks.MONITOR.getDefaultState()); set(w, u, x, 4, -44, ModBlocks.MONITOR.getDefaultState()); }
        fill(w, u, -6, 0, -41, 6, 0, -38, Blocks.RED_CARPET.getDefaultState());
        fill(w, u, -8, 0, -35, 8, 0, -33, Blocks.BLUE_CONCRETE.getDefaultState());
        // лифтовое лобби на оси коридора: север — к штабу, юг — к комплексу
        building(w, u, -4, -14, 4, -8, 5, 'S', p);
        fill(w, u, -1, 1, -14, 1, 3, -14, AIR);
        set(w, u, 0, 0, -11, ModBlocks.LIFT.getDefaultState());
        fill(w, u, 3, 6, -13, 3, 8, -13, AIR);
        for (int y = 1; y <= 8; y++) set(w, u, 3, y, -13, Blocks.LADDER.getDefaultState().with(LadderBlock.FACING, Direction.SOUTH));
        fill(w, u, 3, 5, -14, 3, 9, -14, ModBlocks.REINFORCED_CONCRETE.getDefaultState());
    }

    static void building(ServerWorld w, BlockPos o, int x1, int z1, int x2, int z2, int h, char door, Pal p) {
        fill(w, o, x1, 0, z1, x2, 0, z2, p.floor);
        fill(w, o, x1, 1, z1, x2, h, z2, AIR);
        fill(w, o, x1, 1, z1, x2, h, z1, p.wall); fill(w, o, x1, 1, z2, x2, h, z2, p.wall);
        fill(w, o, x1, 1, z1, x1, h, z2, p.wall); fill(w, o, x2, 1, z1, x2, h, z2, p.wall);
        fill(w, o, x1, h + 1, z1, x2, h + 1, z2, p.roof);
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
    public static void buildSector(ServerWorld w, BlockPos u, int idx, int style) {
        Pal p = pal(style); Sec s = SECS[idx];
        int x1 = s.ox, z1 = s.oz, x2 = s.ox + s.w - 1, z2 = s.oz + s.d - 1;
        BlockState bars = Blocks.IRON_BARS.getDefaultState();
        if (idx >= 2 && idx <= 4) { containment(w, u, s, p, idx); return; }
        building(w, u, x1, z1, x2, z2, 6, s.door, p);
        switch (idx) {
            case 0 -> { // мега-блок Класса-D: два ряда камер вдоль стен + общий двор
                for (int x = x1 + 4; x < x2 - 1; x += 4) { fill(w, u, x, 1, z1 + 1, x, 3, z1 + 5, bars); fill(w, u, x, 1, z2 - 5, x, 3, z2 - 1, bars); }
                fill(w, u, x1 + 1, 1, z1 + 5, x2 - 1, 3, z1 + 5, bars); fill(w, u, x1 + 1, 1, z2 - 5, x2 - 1, 3, z2 - 5, bars);
                for (int x = x1 + 2; x < x2; x += 4) { set(w, u, x, 1, z1 + 2, Blocks.GRAY_CARPET.getDefaultState()); set(w, u, x, 1, z2 - 2, Blocks.GRAY_CARPET.getDefaultState()); }
                fill(w, u, x1 + 3, 0, z1 + 8, x2 - 3, 0, z2 - 8, Blocks.GRAY_CONCRETE.getDefaultState());
                for (int x = x1 + 6; x < x2 - 4; x += 8) { fill(w, u, x, 1, (z1 + z2) / 2, x + 3, 1, (z1 + z2) / 2, Blocks.SPRUCE_PLANKS.getDefaultState()); }
                set(w, u, (x1 + x2) / 2, 1, z1 + 7, ModBlocks.CONTAINMENT_CELL.getDefaultState());
            }
            case 1 -> {
                for (int x = x1 + 3; x < x2 - 1; x += 3) set(w, u, x, 1, z1 + 1, ModBlocks.RESEARCH_TERMINAL.getDefaultState());
                fill(w, u, x1 + 1, 1, z2 - 1, x2 - 1, 2, z2 - 1, Blocks.BOOKSHELF.getDefaultState());
                fill(w, u, x1 + 4, 1, z1 + 8, x2 - 4, 2, z1 + 8, Blocks.GLASS.getDefaultState());
                for (int x = x1 + 5; x < x2 - 3; x += 6) set(w, u, x, 1, z1 + 12, ModBlocks.MONITOR.getDefaultState());
            }
            case 5 -> {
                fill(w, u, x1 + 1, 1, z1 + 1, x2 - 1, 1, z1 + 1, Blocks.BARREL.getDefaultState());
                for (int x = x1 + 2; x < x2; x += 3) set(w, u, x, 1, z2 - 2, Blocks.RED_CARPET.getDefaultState());
            }
            case 6 -> {
                fill(w, u, x1 + 1, 0, z1 + 6, x2 - 1, 0, z1 + 6, Blocks.RED_CONCRETE.getDefaultState());
                for (int x = x1 + 2; x < x2; x += 3) set(w, u, x, 1, z1 + 1, Blocks.IRON_BLOCK.getDefaultState());
                set(w, u, x1 + 3, 1, z2 - 1, Blocks.GRINDSTONE.getDefaultState());
            }
            case 7 -> {
                fill(w, u, x1 + 2, 1, z1 + 2, x2 - 2, 2, z1 + 3, Blocks.COPPER_BLOCK.getDefaultState());
                fill(w, u, x1 + 2, 1, z1 + 5, x2 - 2, 1, z1 + 6, Blocks.REDSTONE_BLOCK.getDefaultState());
            }
            case 9 -> { // арена: стеклянный бокс 15×15 внутри галереи
                int ax1 = x1 + 5, ax2 = x2 - 5, az1 = z1 + 5, az2 = z2 - 5;
                fill(w, u, ax1, 0, az1, ax2, 0, az2, Blocks.BLACK_CONCRETE.getDefaultState());
                for (int i = ax1; i <= ax2; i++) { set(w, u, i, 0, az1, ModBlocks.HAZARD_STRIPES.getDefaultState()); set(w, u, i, 0, az2, ModBlocks.HAZARD_STRIPES.getDefaultState()); }
                for (int i = az1; i <= az2; i++) { set(w, u, ax1, 0, i, ModBlocks.HAZARD_STRIPES.getDefaultState()); set(w, u, ax2, 0, i, ModBlocks.HAZARD_STRIPES.getDefaultState()); }
                fill(w, u, ax1 - 1, 1, az1 - 1, ax2 + 1, 5, az1 - 1, Blocks.GLASS.getDefaultState()); fill(w, u, ax1 - 1, 1, az2 + 1, ax2 + 1, 5, az2 + 1, Blocks.GLASS.getDefaultState());
                fill(w, u, ax1 - 1, 1, az1 - 1, ax1 - 1, 5, az2 + 1, Blocks.GLASS.getDefaultState()); fill(w, u, ax2 + 1, 1, az1 - 1, ax2 + 1, 5, az2 + 1, Blocks.GLASS.getDefaultState());
                fill(w, u, ax1 - 1, 6, az1 - 1, ax2 + 1, 6, az2 + 1, bars);
                set(w, u, (x1 + x2) / 2, 5, (z1 + z2) / 2, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState());
                for (int i = x1 + 3; i < x2 - 2; i += 4) set(w, u, i, 1, z1 + 1, ModBlocks.MONITOR.getDefaultState());
                set(w, u, x1 + 2, 1, z1 + 2, ModBlocks.CONTAINMENT_CELL.getDefaultState());
            }
            case 8 -> {
                fill(w, u, x1 + 4, 0, z1 + 1, x1 + 6, 0, z2 - 1, Blocks.RED_CONCRETE.getDefaultState());
                fill(w, u, x1 + 1, 0, z1 + 4, x2 - 1, 0, z1 + 6, Blocks.RED_CONCRETE.getDefaultState());
            }
            default -> { }
        }
    }

    // ---------- сектор содержания: кабинет → шлюз 1 → тамбур → шлюз 2 → камера ----------
    private static void containment(ServerWorld w, BlockPos u, Sec s, Pal p, int idx) {
        int ox = s.ox, oz = s.oz;
        BlockState glass = Blocks.GLASS.getDefaultState();
        building(w, u, ox, oz, ox + 18, oz + 28, 6, s.door, p);
        // разделители камер и стены коридора
        for (int c = 0; c < 4; c++) { fill(w, u, ox + 6 * c, 1, oz, ox + 6 * c, 6, oz + 12, p.wall); fill(w, u, ox + 6 * c, 1, oz + 16, ox + 6 * c, 6, oz + 28, p.wall); }
        fill(w, u, ox, 1, oz + 12, ox + 18, 6, oz + 12, p.wall); fill(w, u, ox, 1, oz + 16, ox + 18, 6, oz + 16, p.wall);
        for (int c = 0; c < 3; c++) {
            int x0 = ox + 1 + 6 * c, xm = ox + 2 + 6 * c;
            for (boolean south : new boolean[]{false, true}) {
                int wall1 = south ? oz + 21 : oz + 7, ch = south ? oz + 22 : oz + 6, wall2 = south ? oz + 23 : oz + 5;
                int front = south ? oz + 16 : oz + 12, panel = south ? oz + 20 : oz + 8, cellBack = south ? oz + 27 : oz + 1;
                // двери в кабинет с коридора
                fill(w, u, xm, 1, front, xm + 1, 3, front, AIR);
                // стены шлюзов (закрытые): стекло по краям, герметичная дверь в центре
                for (int wz : new int[]{wall1, wall2}) {
                    fill(w, u, x0, 1, wz, x0 + 3, 3, wz, p.wall);
                    fill(w, u, x0, 1, wz, x0, 4, wz, glass); fill(w, u, x0 + 3, 1, wz, x0 + 3, 4, wz, glass);
                    fill(w, u, xm, 1, wz, xm + 1, 3, wz, ModBlocks.AIRLOCK.getDefaultState());
                }
                // отделка камеры: плиточный пол, белая облицовка стен, табличка класса над входом в кабинет
                int zA = south ? oz + 24 : oz + 1, zB = south ? oz + 27 : oz + 4, back = south ? oz + 28 : oz;
                for (int xx = x0; xx <= x0 + 3; xx++) for (int zz = zA; zz <= zB; zz++)
                    set(w, u, xx, 0, zz, ((xx + zz) & 1) == 0 ? Blocks.WHITE_CONCRETE.getDefaultState() : Blocks.LIGHT_GRAY_CONCRETE.getDefaultState());
                fill(w, u, x0, 1, back, x0 + 3, 5, back, Blocks.WHITE_CONCRETE.getDefaultState());
                fill(w, u, x0 - 1, 1, zA, x0 - 1, 5, zB, Blocks.WHITE_CONCRETE.getDefaultState()); fill(w, u, x0 + 4, 1, zA, x0 + 4, 5, zB, Blocks.WHITE_CONCRETE.getDefaultState());
                fill(w, u, xm, 4, front, xm + 1, 4, front, Blocks.GRAY_CONCRETE.getDefaultState());
                // кабинет: пульт и мониторы наблюдения
                set(w, u, xm, 1, panel, ModBlocks.CONTROL_PANEL.getDefaultState());
                set(w, u, x0, 1, panel, ModBlocks.MONITOR.getDefaultState()); set(w, u, x0, 2, panel, ModBlocks.MONITOR.getDefaultState());
                set(w, u, x0 + 3, 1, panel, ModBlocks.MONITOR.getDefaultState()); set(w, u, x0 + 3, 2, panel, ModBlocks.MONITOR.getDefaultState());
                set(w, u, ox + 3 + 6 * c, 6, south ? oz + 19 : oz + 9, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState());
                // камера: наблюдение, разметка пола, свет
                set(w, u, ox + 3 + 6 * c, 4, cellBack, ModBlocks.SECURITY_CAMERA.getDefaultState());
                fill(w, u, x0, 0, south ? oz + 24 : oz + 4, x0 + 3, 0, south ? oz + 24 : oz + 4, ModBlocks.HAZARD_STRIPES.getDefaultState());
                set(w, u, ox + 3 + 6 * c, 6, south ? oz + 25 : oz + 2, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState());
                set(w, u, ox + 3 + 6 * c, 6, ch, ModBlocks.INDUSTRIAL_LIGHT.getDefaultState());
            }
        }
        // таблички-цвет коридора
        fill(w, u, ox + 1, 0, oz + 13, ox + 17, 0, oz + 13, ModBlocks.HAZARD_STRIPES.getDefaultState());
        fill(w, u, ox + 1, 0, oz + 15, ox + 17, 0, oz + 15, ModBlocks.HAZARD_STRIPES.getDefaultState());
    }

    // ---------- геометрия камер (cell 0..17) ----------
    private static Sec secOf(int cell) { return SECS[2 + cell / 6]; }
    private static boolean south(int cell) { return cell % 6 >= 3; }
    private static int col(int cell) { return cell % 3; }

    public static Vec3d cellCenter(BlockPos u, int cell) {
        Sec s = secOf(cell);
        return new Vec3d(u.getX() + s.ox + 3 + 6 * col(cell), u.getY() + 1, u.getZ() + s.oz + (south(cell) ? 26.0 : 3.0));
    }
    public static BlockPos cameraPos(BlockPos u, int cell) {
        Sec s = secOf(cell); return u.add(s.ox + 3 + 6 * col(cell), 4, s.oz + (south(cell) ? 27 : 1));
    }
    public static Vec3d cabinetPos(BlockPos u, int cell) {
        Sec s = secOf(cell); return new Vec3d(u.getX() + s.ox + 3 + 6 * col(cell), u.getY() + 1, u.getZ() + s.oz + (south(cell) ? 19.0 : 10.0));
    }
    public static Vec3d chamberPos(BlockPos u, int cell) {
        Sec s = secOf(cell); return new Vec3d(u.getX() + s.ox + 3 + 6 * col(cell), u.getY() + 1, u.getZ() + s.oz + (south(cell) ? 22.5 : 6.5));
    }
    public static BlockPos panelPos(BlockPos u, int cell) {
        Sec s = secOf(cell); return u.add(s.ox + 2 + 6 * col(cell), 1, s.oz + (south(cell) ? 20 : 8));
    }
    public static Vec3d arenaCenter(BlockPos u) { Sec s = SECS[9]; return new Vec3d(u.getX() + s.ox + s.w / 2.0, u.getY() + 1, u.getZ() + s.oz + s.d / 2.0); }
    /** +1: вход в камеру со стороны +Z (северный ряд), −1: со стороны −Z (южный). */
    public static int entryDir(int cell) { return south(cell) ? -1 : 1; }
    /** Точка в коридоре напротив кабинета. side: -1/0/+1 — слева/центр/справа. */
    public static Vec3d corridorPos(BlockPos u, int cell, int side) {
        Sec s = secOf(cell); return new Vec3d(u.getX() + s.ox + 3 + 6 * col(cell) + side * 1.8, u.getY() + 1, u.getZ() + s.oz + (south(cell) ? 15.5 : 13.5));
    }
    public static Vec3d liftPos(BlockPos base, boolean underground) {
        BlockPos b = underground ? under(base) : base; return new Vec3d(b.getX() + 0.5, b.getY() + 1, b.getZ() - 9.5);
    }
    public static Vec3d receptionPos(BlockPos u) { return new Vec3d(u.getX() + 0.5, u.getY() + 1, u.getZ() + 4.5); }

    /** Номер камеры по позиции пульта (для открытия меню камеры). -1 если не найден. */
    public static int cellAtPanel(BlockPos u, BlockPos pos) {
        for (int c = 0; c < FoundationData.MAX_CELLS; c++) if (panelPos(u, c).equals(pos)) return c;
        return -1;
    }

    /** Открывает/закрывает шлюз: door 0 — со стороны кабинета, 1 — со стороны камеры. */
    public static void setAirlock(ServerWorld w, BlockPos u, int cell, int door, boolean open) {
        Sec s = secOf(cell); boolean so = south(cell);
        int z = door == 0 ? (so ? s.oz + 21 : s.oz + 7) : (so ? s.oz + 23 : s.oz + 5);
        int xm = s.ox + 2 + 6 * col(cell);
        fill(w, u, xm, 1, z, xm + 1, 3, z, open ? AIR : ModBlocks.AIRLOCK.getDefaultState());
    }

    // ---------- вся база ----------
    public static void buildAll(ServerWorld w, BlockPos o, int style, int sectors) {
        BlockPos u = under(o);
        surface(w, o, style);
        carve(w, u, style);
        hall(w, u, style);
        for (int i = 0; i < SECS.length; i++) if ((sectors & (1 << i)) != 0) buildSector(w, u, i, style);
    }

    /** Табличка над входом в кабинет: цвет — класс аномалии (-1 пусто). */
    public static void setPlate(ServerWorld w, BlockPos u, int cell, int cls) {
        Sec s = secOf(cell); boolean so = south(cell);
        int front = so ? s.oz + 16 : s.oz + 12, xm = s.ox + 2 + 6 * col(cell);
        BlockState b = cls < 0 ? Blocks.GRAY_CONCRETE.getDefaultState() : cls == 0 ? Blocks.LIME_CONCRETE.getDefaultState() : cls == 1 ? Blocks.YELLOW_CONCRETE.getDefaultState() : Blocks.RED_CONCRETE.getDefaultState();
        fill(w, u, xm, 4, front, xm + 1, 4, front, b);
    }

    /** Заграждение стройки перед дверью сектора. */
    public static void fence(ServerWorld w, BlockPos u, int idx, boolean on) {
        Sec s = SECS[idx]; int cx = s.ox + s.w / 2, cz = s.oz + s.d / 2;
        int[] pt = switch (s.door) { case 'E' -> new int[]{s.ox + s.w, cz, 0, 1}; case 'W' -> new int[]{s.ox - 1, cz, 0, 1}; case 'S' -> new int[]{cx, s.oz + s.d, 1, 0}; default -> new int[]{cx, s.oz - 1, 1, 0}; };
        for (int k = -1; k <= 1; k++) fence1(w, u, pt[0] + k * pt[2], pt[1] + k * pt[3], on, k == 0);
    }

    private static void fence1(ServerWorld w, BlockPos u, int x, int z, boolean on, boolean post) {
        for (int y = 1; y <= 3; y++) {
            BlockPos p = u.add(x, y, z);
            if (on) { if (w.getBlockState(p).isAir()) w.setBlockState(p, y == 1 && post ? ModBlocks.HAZARD_STRIPES.getDefaultState() : Blocks.IRON_BARS.getDefaultState(), F); }
            else { var st = w.getBlockState(p); if (st.isOf(Blocks.IRON_BARS) || st.isOf(ModBlocks.HAZARD_STRIPES)) w.setBlockState(p, AIR, F); }
        }
    }
}
