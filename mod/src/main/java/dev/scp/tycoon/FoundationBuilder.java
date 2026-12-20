package dev.scp.tycoon;

import dev.scp.tycoon.entity.ModEntities;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.Heightmap;

/**
 * Physical, persistent single-player facility builder.
 * All structures are generated in the Overworld near world spawn, not in the player's current dimension.
 */
public final class FoundationBuilder {
    private FoundationBuilder() { }

    public static void ensureStarter(ServerWorld world, FoundationData data) {
        if (!data.facilityBuilt) {
            BlockPos spawn = findBuildSite(world);
            int x = spawn.getX() - 8;
            int z = spawn.getZ() - 6;
            int y = spawn.getY();
            data.facilityX = x;
            data.facilityY = y;
            data.facilityZ = z;
            buildStarter(world, data);
            data.facilityBuilt = true;
            data.log("Построена стартовая база Фонда у точки спавна. Откройте вкладку «Объект» для расширения.");
        }
        // No automatic personnel: the Director hires or receives every unit through the console.
        data.starterNpcsSpawned = true;
    }

    private static BlockPos findBuildSite(ServerWorld world) {
        BlockPos spawn = world.getSpawnPos();
        // Search a complete 17x13 footprint; the entire foundation must be level, dry and clear.
        for (int radius = 0; radius <= 256; radius += 8) {
            for (int dx = -radius; dx <= radius; dx += 8) for (int dz = -radius; dz <= radius; dz += 8) {
                if (radius > 0 && Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                int x=spawn.getX()+dx, z=spawn.getZ()+dz, minY=Integer.MAX_VALUE, maxY=Integer.MIN_VALUE;
                boolean valid=true;
                for(int sx=-8;sx<=8 && valid;sx++) for(int sz=-6;sz<=6;sz++) {
                    int sy=world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,x+sx,z+sz);
                    minY=Math.min(minY,sy); maxY=Math.max(maxY,sy);
                    BlockPos ground=new BlockPos(x+sx,sy-1,z+sz);
                    if(maxY-minY>1 || sy<=world.getBottomY()+6 || sy>=world.getTopY()-8
                            || !world.getBlockState(ground).isSolidBlock(world,ground)
                            || !world.getBlockState(ground).getFluidState().isEmpty()) { valid=false; break; }
                    for(int yy=sy;yy<=sy+6;yy++) {
                        BlockPos p=new BlockPos(x+sx,yy,z+sz);
                        if(!world.getBlockState(p).getFluidState().isEmpty()
                                || (!world.getBlockState(p).isAir() && !world.getBlockState(p).isReplaceable())) { valid=false; break; }
                    }
                }
                if(valid) return new BlockPos(x,maxY,z);
            }
        }
        // Guaranteed fallback: flatten and clear the full footprint around world spawn before building.
        int x=spawn.getX(), z=spawn.getZ(), y=world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,x,z);
        for(int sx=-8;sx<=8;sx++) for(int sz=-6;sz<=6;sz++) {
            int sy=world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,x+sx,z+sz);
            for(int yy=Math.min(y,sy);yy<Math.max(y,sy);yy++) world.setBlockState(new BlockPos(x+sx,yy,z+sz),Blocks.DIRT.getDefaultState(),3);
            for(int yy=Math.max(y,sy);yy<=Math.max(y,sy)+6;yy++) world.setBlockState(new BlockPos(x+sx,yy,z+sz),Blocks.AIR.getDefaultState(),3);
        }
        return new BlockPos(x,y,z);
    }

    private static dev.scp.tycoon.entity.FoundationNpcEntity spawn(ServerWorld world, net.minecraft.entity.EntityType<? extends dev.scp.tycoon.entity.FoundationNpcEntity> type, double x, double y, double z) {
        dev.scp.tycoon.entity.FoundationNpcEntity entity = type.create(world);
        if (entity != null) {
            entity.refreshPositionAndAngles(x, y, z, world.getRandom().nextFloat() * 360.0F, 0.0F);
            world.spawnEntity(entity);
        }
        return entity;
    }

    private static Block floor(FoundationData d) {
        return switch (Math.floorMod(d.facilityStyle, 3)) {
            case 1 -> ModBlocks.STEEL_PLATE;
            case 2 -> Blocks.POLISHED_ANDESITE;
            default -> ModBlocks.CONCRETE_FLOOR;
        };
    }

    private static Block wall(FoundationData d) {
        return switch (Math.floorMod(d.facilityStyle, 3)) {
            case 1 -> Blocks.IRON_BLOCK;
            case 2 -> Blocks.QUARTZ_BLOCK;
            default -> ModBlocks.CONCRETE_WALL;
        };
    }

    private static Block roof(FoundationData d) {
        return switch (Math.floorMod(d.facilityStyle, 3)) {
            case 1 -> Blocks.IRON_BLOCK;
            case 2 -> Blocks.SMOOTH_QUARTZ;
            default -> ModBlocks.REINFORCED_CONCRETE;
        };
    }

    private static void put(ServerWorld w, int x, int y, int z, Block b) {
        w.setBlockState(new BlockPos(x, y, z), b.getDefaultState(), 3);
    }

    private static void shell(ServerWorld w, FoundationData d, int x, int y, int z, int width, int depth) {
        for (int dx = 0; dx < width; dx++) for (int dz = 0; dz < depth; dz++) {
            put(w, x + dx, y, z + dz, floor(d));
            for (int dy = 1; dy <= 4; dy++) {
                put(w, x + dx, y + dy, z + dz, Blocks.AIR);
                if (dx == 0 || dz == 0 || dx == width - 1 || dz == depth - 1)
                    put(w, x + dx, y + dy, z + dz, wall(d));
            }
            put(w, x + dx, y + 5, z + dz, roof(d));
        }
        // Main entrance on the south side.
        put(w, x + width / 2, y + 1, z + depth - 1, Blocks.AIR);
        put(w, x + width / 2, y + 2, z + depth - 1, Blocks.AIR);
        // Reinforced viewing windows on both long sides.
        for (int dy = 2; dy <= 3; dy++) {
            put(w, x, y + dy, z + depth / 2, ModBlocks.REINFORCED_GLASS);
            put(w, x + width - 1, y + dy, z + depth / 2, ModBlocks.REINFORCED_GLASS);
        }
        put(w, x + 2, y + 4, z + 2, ModBlocks.INDUSTRIAL_LIGHT);
        put(w, x + width - 3, y + 4, z + 2, ModBlocks.INDUSTRIAL_LIGHT);
        put(w, x + 2, y + 4, z + depth - 3, ModBlocks.INDUSTRIAL_LIGHT);
        put(w, x + width - 3, y + 4, z + depth - 3, ModBlocks.INDUSTRIAL_LIGHT);
    }

    public static void spawnRecruits(ServerPlayerEntity player, FoundationData d, int role, int count) {
        ServerWorld world = player.getServer().getOverworld();
        if (!d.facilityBuilt) ensureStarter(world, d);
        for (int i = 0; i < count; i++) {
            double px, pz;
            if (role == 2) {
                px = d.facilityX + 12.2 + (i % 3) * 0.7;
                pz = d.facilityZ + 9.2 + (i / 3) * 0.35;
                spawn(world, ModEntities.CLASS_D, px, d.facilityY + 1, pz);
            } else if (role == 1) {
                px = d.facilityX + 11.2 + (i % 3) * 0.9;
                pz = d.facilityZ + 4.2 + (i / 3) * 0.5;
                dev.scp.tycoon.entity.FoundationNpcEntity member = spawn(world, ModEntities.GUARD, px, d.facilityY + 1, pz);
                if (member != null) member.setMtfMember(true, i == 0);
            } else {
                px = d.facilityX + 2.2 + (i % 3) * 1.2;
                pz = d.facilityZ + 3.2 + (i / 3) * 0.6;
                spawn(world, ModEntities.SCIENTIST, px, d.facilityY + 1, pz);
            }
        }
    }

    public static int removeRecruits(ServerWorld world, FoundationData d, int role, int count) {
        net.minecraft.entity.EntityType<? extends dev.scp.tycoon.entity.FoundationNpcEntity> type =
                role == 2 ? ModEntities.CLASS_D : role == 1 ? ModEntities.GUARD : ModEntities.SCIENTIST;
        Box area = new Box(d.facilityX - 96, d.facilityY - 24, d.facilityZ - 96,
                d.facilityX + 112, d.facilityY + 32, d.facilityZ + 48);
        java.util.List<? extends dev.scp.tycoon.entity.FoundationNpcEntity> candidates =
                world.getEntitiesByType(type, area, entity -> role != 1 || !entity.isMtfMember());
        BlockPos center = new BlockPos(d.facilityX + 8, d.facilityY + 1, d.facilityZ + 6);
        int removed = 0;
        for (int i = 0; i < count && !candidates.isEmpty(); i++) {
            dev.scp.tycoon.entity.FoundationNpcEntity nearest = null;
            double best = Double.MAX_VALUE;
            for (dev.scp.tycoon.entity.FoundationNpcEntity entity : candidates) {
                if (entity.isRemoved()) continue;
                double distance = entity.squaredDistanceTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
                if (distance < best) { best = distance; nearest = entity; }
            }
            if (nearest == null) break;
            nearest.discard();
            removed++;
        }
        return removed;
    }

    private static void buildStarter(ServerWorld w, FoundationData d) {
        int x = d.facilityX, y = d.facilityY, z = d.facilityZ;
        shell(w, d, x, y, z, 17, 13);

        // Internal partitions divide the site into a command center, research room,
        // staff room and a first containment chamber. Doorways remain open.
        for (int dz = 1; dz < 12; dz++) {
            if (dz == 5 || dz == 6 || dz == 7) continue;
            for (int dy = 1; dy <= 3; dy++) put(w, x + 8, y + dy, z + dz, wall(d));
        }
        for (int dx = 1; dx < 16; dx++) {
            if (dx >= 7 && dx <= 9) continue;
            for (int dy = 1; dy <= 3; dy++) put(w, x + dx, y + dy, z + 6, wall(d));
        }

        put(w, x + 3, y + 1, z + 3, ModBlocks.DIRECTOR_CONSOLE);
        put(w, x + 12, y + 1, z + 3, ModBlocks.RESEARCH_TERMINAL);
        put(w, x + 14, y + 1, z + 3, ModBlocks.POWER_GENERATOR);
        put(w, x + 11, y + 1, z + 9, ModBlocks.CONTAINMENT_CELL);
        put(w, x + 14, y + 1, z + 8, ModBlocks.POWER_GENERATOR);
        put(w, x + 3, y + 1, z + 9, ModBlocks.CAFETERIA);
        put(w, x + 5, y + 1, z + 9, ModBlocks.MEDICAL_BAY);
        put(w, x + 2, y + 1, z + 3, ModBlocks.GUARD_POST);
        // Mark the entrance and the first containment perimeter.
        for (int dx = 6; dx <= 10; dx++) if (dx != 8) put(w, x + dx, y, z + 12, ModBlocks.HAZARD_STRIPES);
        for (int dz = 13; dz <= 16; dz++) for (int dx = 6; dx <= 10; dx++)
            put(w, x + dx, y, z + dz, (dx == 6 || dx == 10) ? ModBlocks.HAZARD_STRIPES : floor(d));
        put(w, x + 6, y + 3, z + 12, ModBlocks.INDUSTRIAL_LIGHT);
        put(w, x + 10, y + 3, z + 12, ModBlocks.INDUSTRIAL_LIGHT);
        for (int dx = 10; dx <= 15; dx++) put(w, x + dx, y, z + 7, ModBlocks.HAZARD_STRIPES);
    }

    private static void buildNorthConnector(ServerWorld w, FoundationData d, int centerX, int corridorZ) {
        int y = d.facilityY;
        for (int dy = 1; dy <= 2; dy++) {
            put(w, centerX, y + dy, corridorZ + 1, Blocks.AIR);
            put(w, centerX, y + dy, corridorZ - 1, Blocks.AIR);
        }
        put(w, centerX, y, corridorZ, floor(d));
        put(w, centerX, y + 5, corridorZ, roof(d));
        for (int dy = 1; dy <= 4; dy++) {
            put(w, centerX - 1, y + dy, corridorZ, wall(d));
            put(w, centerX + 1, y + dy, corridorZ, wall(d));
        }
    }

    private static void buildModule(ServerWorld w, FoundationData d, int x, int z, int width, int depth) {
        shell(w, d, x, d.facilityY, z, width, depth);
        put(w, x + width / 2, d.facilityY + 1, z, Blocks.AIR);
        put(w, x + width / 2, d.facilityY + 2, z, Blocks.AIR);
    }


    private static void buildHelipad(ServerWorld w, FoundationData d) {
        int x=d.facilityX+4, z=d.facilityZ+19, y=d.facilityY;
        for(int dx=0;dx<9;dx++) for(int dz=0;dz<9;dz++)
            put(w,x+dx,y,z+dz,(dx==0||dz==0||dx==8||dz==8)?Blocks.YELLOW_CONCRETE:Blocks.LIGHT_GRAY_CONCRETE);
        for(int dx=2;dx<=6;dx++) put(w,x+dx,y+2,z+4,Blocks.IRON_BLOCK);
        put(w,x+3,y+3,z+4,Blocks.GLASS); put(w,x+4,y+3,z+4,Blocks.GLASS);
        for(int dz=1;dz<=3;dz++) put(w,x+6,y+2,z+dz,Blocks.IRON_BLOCK);
        for(int dx=1;dx<=7;dx++) put(w,x+dx,y+4,z+4,Blocks.IRON_BARS);
        for(int dx=2;dx<=6;dx++){put(w,x+dx,y+1,z+3,Blocks.IRON_BARS);put(w,x+dx,y+1,z+5,Blocks.IRON_BARS);}
    }

    private static void deliverStarterClassD(ServerPlayerEntity player, FoundationData d) {
        ServerWorld w=player.getServer().getOverworld();
        buildHelipad(w,d);
        for(int i=0;i<6;i++) spawn(w,ModEntities.CLASS_D,d.facilityX+6.5+(i%3),d.facilityY+1,d.facilityZ+22.5+(i/3));
        d.dclass+=6; d.starterDDelivered=true;
        d.log("Вертолёт доставил первую партию: 6 заключённых класса-D.");
        player.sendMessage(net.minecraft.text.Text.literal("Прибыл вертолёт с шестью заключёнными класса-D."),false);
    }

    public static void perform(ServerPlayerEntity player, FoundationData d, int action) {
        ServerWorld world = player.getServer().getOverworld();
        if (!d.facilityBuilt) {
            ensureStarter(world, d);
        }
        int x = d.facilityX, y = d.facilityY, z = d.facilityZ;
        if (action >= 30 && action <= 34) {
            switch(action) {
                case 30 -> { if(d.starterDDelivered){d.log("Первая партия класса-D уже доставлена.");return;} deliverStarterClassD(player,d); }
                case 31 -> { if(d.starterSectorBuilt){d.log("Первый сектор уже построен.");return;} buildModule(world,d,x+17,z+2,9,9); put(world,x+21,y+1,z+4,ModBlocks.LABORATORY); put(world,x+23,y+1,z+4,ModBlocks.ANOMALY_SCANNER); d.eastWing=1; d.starterSectorBuilt=true; d.log("Бесплатно открыт первый исследовательский сектор."); }
                case 32 -> { if(d.starterWorkersHired){d.log("Стартовые сотрудники уже наняты.");return;} for(int i=0;i<3;i++) spawn(world,ModEntities.SCIENTIST,x+2.5+i,y+1,z+3.5); d.staff+=3; d.starterWorkersHired=true; d.log("Бесплатно наняты первые три сотрудника Фонда."); }
                case 33 -> { if(d.starterCameraInstalled){d.log("Первая камера CCTV уже установлена.");return;} put(world,x+10,y+3,z+8,ModBlocks.CCTV_CAMERA); put(world,x+12,y+1,z+8,ModBlocks.CCTV_MONITOR); d.starterCameraInstalled=true; d.log("Первая камера CCTV установлена бесплатно."); }
                case 34 -> { if(!d.spend(30_000)) return; if(!RecoveryManager.start(player,d)) d.money+=30_000; }
            }
            return;
        }
        switch (action) {
            case 20 -> {
                if (d.eastWing >= 1) { d.log("Восточное крыло уже построено."); return; }
                if (!d.spend(450_000)) return;
                buildModule(world, d, x + 17, z + 2, 9, 9);
                put(world, x + 21, y + 1, z + 4, ModBlocks.LABORATORY);
                put(world, x + 23, y + 1, z + 4, ModBlocks.ANOMALY_SCANNER);
                d.eastWing = 1;
                d.log("Построено восточное исследовательское крыло. Лаборатория и сканер установлены.");
            }
            case 21 -> {
                if (d.extraChambers >= 12) { d.log("Достигнут лимит дополнительных камер (12)."); return; }
                if (!d.spend(350_000)) return;
                int index = d.extraChambers;
                int cx = x + 4;
                int cz = z - 10 - index * 10;
                buildModule(world, d, cx, cz, 9, 9);
                buildNorthConnector(world, d, cx + 4, z - index * 10 - 1);
                put(world, cx + 2, y + 1, cz + 2, ModBlocks.CONTAINMENT_CELL);
                put(world, cx + 2, y + 3, cz + 2, ModBlocks.CCTV_CAMERA);
                put(world, cx + 4, y + 1, cz + 6, ModBlocks.CCTV_MONITOR);
                put(world, cx + 6, y + 1, cz + 2, ModBlocks.POWER_GENERATOR);
                put(world, cx + 4, y + 1, cz + 4, ModBlocks.SCP_CONTAINMENT_FRAME);
                d.extraChambers++;
                d.log("Построена дополнительная камера содержания №" + d.extraChambers + " с отдельным CCTV-контуром.");
            }
            case 22 -> {
                if (d.staffWing >= 1) { d.log("Жилое крыло персонала уже построено."); return; }
                if (!d.spend(300_000)) return;
                buildModule(world, d, x - 9, z + 2, 9, 9);
                for (int dy = 1; dy <= 2; dy++) {
                    put(world, x, y + dy, z + 6, Blocks.AIR);
                    put(world, x - 1, y + dy, z + 6, Blocks.AIR);
                }
                put(world, x - 7, y + 1, z + 3, ModBlocks.CAFETERIA);
                put(world, x - 5, y + 1, z + 3, ModBlocks.MEDICAL_BAY);
                put(world, x - 3, y + 1, z + 3, ModBlocks.VENTILATION);
                d.staffWing = 1;
                d.log("Построено жилое крыло персонала: столовая, медпункт и вентиляция.");
            }
            case 23 -> {
                if (d.powerLevel >= 5) { d.log("Энергосистема уже улучшена до максимума."); return; }
                long cost = 500_000L * d.powerLevel * d.powerLevel;
                if (!d.spend(cost)) return;
                d.powerLevel++;
                put(world, x + 14, y + 1, z + 3 + d.powerLevel, ModBlocks.POWER_GENERATOR);
                d.log("Установлен дополнительный генератор. Уровень энергосистемы: " + d.powerLevel + "/5.");
            }
            case 24 -> {
                if (!d.spend(15_000)) return;
                d.facilityStyle = (d.facilityStyle + 1) % 3;
                reskin(world, d);
                String[] styles = {"Бетонный комплекс", "Индустриальная сталь", "Светлый лабораторный"};
                d.log("Стиль комплекса изменён: " + styles[d.facilityStyle] + ".");
            }
            default -> { }
        }
    }

    private static void reskin(ServerWorld w, FoundationData d) {
        int x = d.facilityX, y = d.facilityY, z = d.facilityZ;
        reskinShell(w, d, x, z, 17, 13);
        // Repaint the two internal partition walls while preserving their door openings.
        for (int dz = 1; dz < 12; dz++) {
            BlockPos p = new BlockPos(x + 8, y + 1, z + dz);
            if (!w.getBlockState(p).isAir()) for (int dy = 1; dy <= 3; dy++) put(w, x + 8, y + dy, z + dz, wall(d));
        }
        for (int dx = 1; dx < 16; dx++) {
            BlockPos p = new BlockPos(x + dx, y + 1, z + 6);
            if (!w.getBlockState(p).isAir()) for (int dy = 1; dy <= 3; dy++) put(w, x + dx, y + dy, z + 6, wall(d));
        }
        if (d.eastWing > 0) reskinShell(w, d, x + 17, z + 2, 9, 9);
        if (d.staffWing > 0) reskinShell(w, d, x - 9, z + 2, 9, 9);
        for (int i = 0; i < d.extraChambers; i++) {
            int cx = x + 4;
            int cz = z - 10 - i * 10;
            reskinShell(w, d, cx, cz, 9, 9);
        }
    }

    private static void reskinShell(ServerWorld w, FoundationData d, int x, int z, int width, int depth) {
        int y = d.facilityY;
        for (int dx = 0; dx < width; dx++) for (int dz = 0; dz < depth; dz++) {
            put(w, x + dx, y, z + dz, floor(d));
            if (dx == 0 || dz == 0 || dx == width - 1 || dz == depth - 1) {
                for (int dy = 1; dy <= 4; dy++) {
                    BlockPos p = new BlockPos(x + dx, y + dy, z + dz);
                    if (!w.getBlockState(p).isAir() && !w.getBlockState(p).isOf(ModBlocks.REINFORCED_GLASS)) put(w, x + dx, y + dy, z + dz, wall(d));
                }
            }
            put(w, x + dx, y + 5, z + dz, roof(d));
        }
    }
}
