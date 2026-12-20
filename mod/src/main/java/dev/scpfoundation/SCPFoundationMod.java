package dev.scpfoundation;

import dev.scpfoundation.network.BuildActionPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SCPFoundationMod implements ModInitializer {
    public static final String MOD_ID = "scp_foundation_tycoon";
    public static final Logger LOGGER = LoggerFactory.getLogger("SCP Foundation");

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(BuildActionPayload.ID, BuildActionPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BuildActionPayload.ID, (payload, context) ->
            context.server().execute(() -> handleAction(context.player(), payload)));
        LOGGER.info("SCP Foundation Tycoon management systems loaded.");
    }

    private static void handleAction(ServerPlayerEntity player, BuildActionPayload payload) {
        ServerWorld world = player.getServerWorld();
        FoundationData data = FoundationData.get(world);
        BlockPos p = player.getBlockPos().add(4, 0, 4);
        switch (payload.action()) {
            case 0 -> {
                if (!data.starterBuilt()) {
                    buildBase(world, p);
                    data.setStarterBuilt();
                    player.sendMessage(Text.literal("§c[ФОНД] §fСтартовый объект построен. Бюджет: §e" + data.credits() + " кредитов"), false);
                } else player.sendMessage(Text.literal("§c[ФОНД] §fСтартовый объект уже зарегистрирован."), false);
            }
            case 1 -> {
                int size = payload.size();
                if (size >= 5 && size <= 15 && data.spend(100 + size * 5)) {
                    buildRoom(world, buildPosition(player, data), size);
                    player.sendMessage(Text.literal("§c[СТРОЙКА] §fКомната " + size + "×" + size + " готова. Остаток: §e" + data.credits()), false);
                } else noFunds(player);
            }
            case 2 -> hire(player, world, data, p, "researcher", "Учёный", 180);
            case 3 -> hire(player, world, data, p, "guard", "Сотрудник службы безопасности", 150);
            case 4 -> hire(player, world, data, p, "engineer", "Инженер", 170);
            case 5 -> hire(player, world, data, p, "medic", "Медик", 160);
            case 6 -> hire(player, world, data, p, "dclass", "Подопытный D-класса", 50);
            case 7 -> {
                if (data.spend(100)) {
                    buildOperationArea(world, buildPosition(player, data));
                    data.operationCompleted();
                    data.addResearch(15);
                    player.sendMessage(Text.literal("§6[ОПЕРАЦИЯ ЗАВЕРШЕНА] §fУчебная операция выполнена. Награда: §a350 кредитов§f, исследование +15. Всего операций: " + data.completedOperations()), false);
                } else noFunds(player);
            }
            case 8 -> {
                if (data.spend(350)) {
                    buildCouncilRoom(world, buildPosition(player, data));
                    player.sendMessage(Text.literal("§5[СОВЕТ O5] §fЗал заседаний Совета O5 построен."), false);
                } else noFunds(player);
            }
            case 9 -> {
                if (data.spend(250)) {
                    buildResearchLab(world, buildPosition(player, data));
                    data.addResearch(10);
                    player.sendMessage(Text.literal("§b[ИССЛЕДОВАНИЯ] §fЛаборатория построена. Очки исследований: " + data.research()), false);
                } else noFunds(player);
            }
            case 10 -> {
                if (data.spend(300)) {
                    buildGenerator(world, buildPosition(player, data));
                    player.sendMessage(Text.literal("§e[ЭНЕРГЕТИКА] §fГенератор установлен. Энергосистема объекта готова к расширению."), false);
                } else noFunds(player);
            }
            case 11 -> {
                if (data.spend(220)) {
                    buildContainment(world, buildPosition(player, data));
                    player.sendMessage(Text.literal("§c[СОДЕРЖАНИЕ] §fКамера SCP-173 подготовлена. Сама аномалия пока представлена макетом камеры."), false);
                } else noFunds(player);
            }
            case 12 -> {
                data.toggleLockdown();
                if (data.lockdown()) {
                    data.setAlertLevel(3);
                    player.sendMessage(Text.literal("§4[ТРЕВОГА] §fРежим полной блокировки включён. Ограничьте перемещение по объекту."), false);
                } else {
                    data.setAlertLevel(0);
                    player.sendMessage(Text.literal("§a[СИСТЕМА] §fРежим блокировки снят."), false);
                }
            }
            case 13 -> showStatus(player, data);
            case 14 -> {
                data.addResearch(5);
                player.sendMessage(Text.literal("§b[ИССЛЕДОВАНИЯ] §fПроведён базовый анализ данных. Очки исследований: " + data.research()), false);
            }
            case 15 -> {
                if (data.spend(200)) {
                    data.earn(275);
                    player.sendMessage(Text.literal("§a[ФИНАНСЫ] §fВыполнен контракт снабжения: чистая прибыль 75 кредитов."), false);
                } else noFunds(player);
            }
            default -> player.sendMessage(Text.literal("§c[ФОНД] §fНеизвестное действие меню."), false);
        }
    }

    private static BlockPos buildPosition(ServerPlayerEntity player, FoundationData data) {
        int index = data.allocateBuildingIndex();
        return player.getBlockPos().add(4 + (index % 4) * 18, 0, 4 + (index / 4) * 18);
    }

    private static void hire(ServerPlayerEntity player, ServerWorld world, FoundationData data, BlockPos p, String role, String title, int cost) {
        if (!data.spend(cost)) { noFunds(player); return; }
        data.hire(role);
        VillagerEntity npc = EntityType.VILLAGER.create(world);
        if (npc != null) {
            npc.refreshPositionAndAngles(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0, 0);
            npc.setCustomName(Text.literal(title + " №" + staffCount(data, role)));
            npc.setCustomNameVisible(true);
            world.spawnEntity(npc);
        }
        player.sendMessage(Text.literal("§a[КАДРЫ] §fНанят: " + title + ". Остаток бюджета: §e" + data.credits()), false);
    }

    private static int staffCount(FoundationData d, String role) {
        return switch (role) {
            case "researcher" -> d.researchers();
            case "guard" -> d.guards();
            case "engineer" -> d.engineers();
            case "medic" -> d.medics();
            default -> d.dClass();
        };
    }

    private static void noFunds(ServerPlayerEntity player) {
        player.sendMessage(Text.literal("§c[ФИНАНСЫ] §fНедостаточно средств. Откройте финансовый отчёт в меню директора."), false);
    }

    private static void showStatus(ServerPlayerEntity p, FoundationData d) {
        p.sendMessage(Text.literal("§c§lSCP FOUNDATION // ОТЧЁТ ДИРЕКТОРА"), false);
        p.sendMessage(Text.literal("§fБюджет: §e" + d.credits() + " §f| Энергия: §b" + d.power() + "% §f| Тревога: §c" + d.alertLevel()), false);
        p.sendMessage(Text.literal("§fУчёные: §b" + d.researchers() + " §fОхрана: §b" + d.guards() + " §fИнженеры: §b" + d.engineers() + " §fМедики: §b" + d.medics() + " §fD-класс: §6" + d.dClass()), false);
        p.sendMessage(Text.literal("§fИсследования: §b" + d.research() + " §f| Операции: §a" + d.completedOperations() + " §f| Блокировка: " + (d.lockdown() ? "§cАКТИВНА" : "§aНЕТ")), false);
    }

    private static void buildBase(ServerWorld w, BlockPos p) {
        fill(w, p.add(-2,-1,-2), p.add(17,-1,17), Blocks.GRAY_CONCRETE);
        fill(w, p.add(-2,0,-2), p.add(17,5,17), Blocks.AIR);
        shell(w, p, p.add(15,5,15), Blocks.IRON_BLOCK);
        fill(w, p.add(1,0,1), p.add(14,0,14), Blocks.SMOOTH_STONE);
        fill(w, p.add(7,0,0), p.add(8,3,0), Blocks.AIR);
        fill(w, p.add(1,1,1), p.add(14,1,1), Blocks.RED_CONCRETE);
        fill(w, p.add(5,1,2), p.add(5,4,14), Blocks.IRON_BLOCK);
        fill(w, p.add(10,1,2), p.add(10,4,14), Blocks.IRON_BLOCK);
        fill(w, p.add(5,1,7), p.add(10,4,7), Blocks.IRON_BLOCK);
        fill(w, p.add(5,1,6), p.add(5,3,6), Blocks.AIR);
        fill(w, p.add(10,1,11), p.add(10,3,11), Blocks.AIR);
        fill(w, p.add(11,0,8), p.add(14,0,14), Blocks.POLISHED_DEEPSLATE);
        fill(w, p.add(12,1,10), p.add(13,1,12), Blocks.IRON_BARS);
        for (int x : new int[]{2,7,12}) for (int z : new int[]{3,12})
            w.setBlockState(p.add(x,4,z), Blocks.SEA_LANTERN.getDefaultState(), 3);
    }

    private static void buildRoom(ServerWorld w, BlockPos p, int size) {
        fill(w,p.add(0,-1,0),p.add(size,-1,size),Blocks.GRAY_CONCRETE);
        fill(w,p,p.add(size,4,size),Blocks.AIR);
        shell(w,p,p.add(size,4,size),Blocks.IRON_BLOCK);
        fill(w,p.add(1,0,1),p.add(size-1,0,size-1),Blocks.SMOOTH_STONE);
        fill(w,p.add(size/2,0,0),p.add(size/2,2,0),Blocks.AIR);
        for(int x=2;x<size;x+=4) w.setBlockState(p.add(x,3,2),Blocks.SEA_LANTERN.getDefaultState(),3);
    }

    private static void buildCouncilRoom(ServerWorld w, BlockPos p) {
        buildRoom(w,p,15);
        fill(w,p.add(3,0,6),p.add(12,0,8),Blocks.BLACK_CONCRETE);
        fill(w,p.add(6,1,6),p.add(9,2,8),Blocks.RED_CONCRETE);
        for(int x=4;x<=11;x+=2) fill(w,p.add(x,1,4),p.add(x,2,4),Blocks.DARK_OAK_PLANKS);
    }

    private static void buildResearchLab(ServerWorld w, BlockPos p) {
        buildRoom(w,p,11);
        fill(w,p.add(2,0,2),p.add(8,0,8),Blocks.WHITE_CONCRETE);
        fill(w,p.add(3,1,3),p.add(7,1,7),Blocks.LIGHT_BLUE_STAINED_GLASS);
        fill(w,p.add(4,1,4),p.add(6,1,6),Blocks.IRON_BLOCK);
    }

    private static void buildGenerator(ServerWorld w, BlockPos p) {
        buildRoom(w,p,11);
        fill(w,p.add(3,0,3),p.add(7,2,7),Blocks.IRON_BLOCK);
        fill(w,p.add(4,1,4),p.add(6,2,6),Blocks.LIGHTNING_ROD);
        fill(w,p.add(2,0,2),p.add(8,0,8),Blocks.POLISHED_DEEPSLATE);
    }

    private static void buildContainment(ServerWorld w, BlockPos p) {
        buildRoom(w,p,11);
        fill(w,p.add(3,0,3),p.add(7,0,7),Blocks.BLACK_CONCRETE);
        fill(w,p.add(3,1,3),p.add(3,3,7),Blocks.IRON_BARS);
        fill(w,p.add(7,1,3),p.add(7,3,7),Blocks.IRON_BARS);
        fill(w,p.add(4,1,3),p.add(6,3,3),Blocks.IRON_BARS);
        fill(w,p.add(4,1,7),p.add(6,3,7),Blocks.IRON_BARS);
        fill(w,p.add(4,1,4),p.add(6,1,6),Blocks.POLISHED_BLACKSTONE);
    }

    private static void buildOperationArea(ServerWorld w, BlockPos p) {
        buildRoom(w,p,9);
        fill(w,p.add(2,1,2),p.add(6,1,6),Blocks.YELLOW_CONCRETE);
        fill(w,p.add(4,1,2),p.add(4,3,2),Blocks.RED_CONCRETE);
        fill(w,p.add(2,1,4),p.add(6,1,4),Blocks.RED_CONCRETE);
    }

    private static void shell(ServerWorld w, BlockPos a, BlockPos b, Block block) {
        for(int x=a.getX();x<=b.getX();x++) for(int y=a.getY();y<=b.getY();y++) for(int z=a.getZ();z<=b.getZ();z++)
            if(x==a.getX()||x==b.getX()||y==a.getY()||y==b.getY()||z==a.getZ()||z==b.getZ())
                w.setBlockState(new BlockPos(x,y,z),block.getDefaultState(),3);
    }
    private static void fill(ServerWorld w, BlockPos a, BlockPos b, Block block) {
        BlockPos min=new BlockPos(Math.min(a.getX(),b.getX()),Math.min(a.getY(),b.getY()),Math.min(a.getZ(),b.getZ()));
        BlockPos max=new BlockPos(Math.max(a.getX(),b.getX()),Math.max(a.getY(),b.getY()),Math.max(a.getZ(),b.getZ()));
        for(BlockPos pos:BlockPos.iterate(min,max)) w.setBlockState(pos,block.getDefaultState(),3);
    }
}
