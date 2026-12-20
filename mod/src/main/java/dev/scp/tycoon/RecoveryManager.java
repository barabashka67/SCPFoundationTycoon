package dev.scp.tycoon;

import dev.scp.tycoon.entity.FoundationNpcEntity;
import dev.scp.tycoon.entity.ModEntities;
import dev.scp.tycoon.entity.Scp049Entity;
import dev.scp.tycoon.entity.Scp096Entity;
import dev.scp.tycoon.entity.Scp173Entity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** World discovery, visible recovery beacon and a timed MTF-style recovery operation. */
public final class RecoveryManager {
    private static final Map<UUID, Mission> MISSIONS = new HashMap<>();
    private RecoveryManager() { }

    private static final class Mission {
        final UUID owner, subject;
        final List<UUID> team;
        int ticks;
        Mission(UUID owner, UUID subject, List<UUID> team) { this.owner=owner; this.subject=subject; this.team=team; }
    }

    public static boolean start(ServerPlayerEntity player, FoundationData data) {
        if (!data.facilityBuilt || !data.starterCameraInstalled) {
            data.log("Нельзя отправить группу: сначала установите первую камеру CCTV в стартовой камере.");
            return false;
        }
        if (MISSIONS.containsKey(player.getUuid())) {
            data.log("Группа захвата уже выполняет операцию. Дождитесь доставки объекта.");
            return false;
        }
        ServerWorld world=player.getServer().getOverworld();
        BlockPos site=null;
        for(int attempt=0;attempt<40;attempt++) {
            int x=player.getBlockX()+world.getRandom().nextBetween(-64,64);
            int z=player.getBlockZ()+world.getRandom().nextBetween(-64,64);
            if(Math.abs(x-data.facilityX)<40 && Math.abs(z-data.facilityZ)<40) continue;
            int y=world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES,x,z);
            BlockPos p=new BlockPos(x,y,z);
            if(world.getBlockState(p.down()).isSolidBlock(world,p.down())
                    && world.getBlockState(p).isAir() && world.getBlockState(p.up()).isAir()
                    && world.getBlockState(p).getFluidState().isEmpty()) { site=p; break; }
        }
        if(site==null) { data.log("Не удалось найти безопасную площадку для обнаружения. Попробуйте в другой местности."); return false; }

        EntityType<?>[] catalogue = {
            ModEntities.SCP_173,ModEntities.SCP_049,ModEntities.SCP_096,
            ModEntities.SCP_106,ModEntities.SCP_682,ModEntities.SCP_939,ModEntities.SCP_999,
            ModEntities.SCP_008,ModEntities.SCP_035,ModEntities.SCP_131,ModEntities.SCP_076,
            ModEntities.SCP_087_1,ModEntities.SCP_1048,ModEntities.SCP_1048_A,
            ModEntities.SCP_457,ModEntities.SCP_3199,ModEntities.SCP_966,ModEntities.SCP_1507
        };
        Entity subject=catalogue[world.getRandom().nextInt(catalogue.length)].create(world);
        String anomalyId=subject==null?"unknown":net.minecraft.registry.Registries.ENTITY_TYPE.getId(subject.getType()).getPath().replace("scp_","");
        if(subject==null) { data.log("Ошибка формирования объекта обнаружения."); return false; }
        subject.refreshPositionAndAngles(site,world.getRandom().nextFloat()*360F,0F);
        subject.setInvulnerable(true);
        if(subject instanceof net.minecraft.entity.LivingEntity living) living.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING,2400,0,false,false));
        world.spawnEntity(subject);

        List<UUID> team=new ArrayList<>();
        for(int i=0;i<3;i++) {
            FoundationNpcEntity agent=ModEntities.GUARD.create(world);
            if(agent==null) continue;
            agent.refreshPositionAndAngles(site.getX()+2+i,site.getY(),site.getZ()+2,world.getRandom().nextFloat()*360F,0F);
            agent.setInvulnerable(true);
            world.spawnEntity(agent);
            team.add(agent.getUuid());
        }
        MISSIONS.put(player.getUuid(),new Mission(player.getUuid(),subject.getUuid(),team));
        data.log("ОБНАРУЖЕНИЕ: SCP-"+anomalyId+" отмечен маяком. Группа захвата выдвинулась к координатам "+site.getX()+", "+site.getY()+", "+site.getZ()+".");
        player.sendMessage(net.minecraft.text.Text.literal("Обнаружен SCP. На карте операции отмечена светящаяся цель; группа захвата уже выехала."),false);
        return true;
    }

    public static void tick(MinecraftServer server) {
        if(MISSIONS.isEmpty()) return;
        ServerWorld world=server.getOverworld();
        List<UUID> complete=new ArrayList<>();
        for(Mission m:MISSIONS.values()) {
            m.ticks++;
            if(m.ticks<2400) continue;
            Entity subject=world.getEntity(m.subject);
            if(subject!=null && !subject.isRemoved()) {
                FoundationData data=FoundationState.get(server).of(m.owner);
                subject.setInvulnerable(false);
                if(subject instanceof net.minecraft.entity.LivingEntity living) living.removeStatusEffect(StatusEffects.GLOWING);
                if(subject instanceof net.minecraft.entity.mob.MobEntity mob) mob.setAiDisabled(true);
                subject.refreshPositionAndAngles(data.facilityX+12.5,data.facilityY+1,data.facilityZ+9.5,0,0);
                data.euclid++;
                String recoveredId=subject.getType().toString().replace("scptycoon:scp_","");
                data.scpArchive.add("SCP-"+recoveredId+" — доставлен группой захвата [класс уточняется]");
                data.log("ОПЕРАЦИЯ ЗАВЕРШЕНА: объект доставлен в камеру содержания. +1 Euclid.");
                ServerPlayerEntity owner=server.getPlayerManager().getPlayer(m.owner);
                if(owner!=null) Net.sendState(owner,data,-1);
                FoundationState.get(server).markDirty();
            }
            for(UUID id:m.team) {
                Entity agent=world.getEntity(id);
                if(agent!=null) agent.discard();
            }
            complete.add(m.owner);
        }
        for(UUID id:complete) MISSIONS.remove(id);
    }
}
