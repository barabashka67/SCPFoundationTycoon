package dev.scp.tycoon.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

/**
 * Shared server-side implementation for the extended anomaly roster.
 * Every registry entry has its own identifier, texture and behavior profile.
 */
public class ScpAnomalyEntity extends ZombieEntity {
    private int abilityCooldown;
    private boolean passive;

    public ScpAnomalyEntity(EntityType<? extends ScpAnomalyEntity> type, World world) {
        super(type, world);
        String id=net.minecraft.registry.Registries.ENTITY_TYPE.getId(type).getPath();
        passive=id.endsWith("scp_999") || id.endsWith("scp_131");
        setCanPickUpLoot(false);
        setPersistent();
    }

    @Override
    protected void initGoals() {
        String id=net.minecraft.registry.Registries.ENTITY_TYPE.getId(getType()).getPath();
        if (!id.endsWith("scp_999") && !id.endsWith("scp_131")) {
            this.goalSelector.add(1,new MeleeAttackGoal(this,id.endsWith("scp_682")?1.45D:1.12D,true));
        }
        this.goalSelector.add(5,new WanderAroundFarGoal(this,id.endsWith("scp_682")?0.55D:0.8D));
        this.goalSelector.add(7,new LookAtEntityGoal(this,PlayerEntity.class,16.0F));
        this.goalSelector.add(8,new LookAroundGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) return;
        String id=getType().toString();
        if (abilityCooldown>0) abilityCooldown--;

        if (id.endsWith("scp_999") || id.endsWith("scp_131")) {
            setTarget(null);
            getNavigation().stop();
            for(PlayerEntity p:getWorld().getPlayers()) {
                if(p.squaredDistanceTo(this)<64.0D) {
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION,100,0,true,false));
                    p.addStatusEffect(new StatusEffectInstance(StatusEffects.SATURATION,100,0,true,false));
                }
            }
            return;
        }

        if (id.endsWith("scp_682")) {
            if (getHealth()<getMaxHealth() && age%40==0) heal(2.0F);
            if(getTarget()==null) {
                PlayerEntity p=getWorld().getClosestPlayer(this,24.0D);
                if(p!=null) setTarget(p);
            }
        } else if (id.endsWith("scp_939")) {
            setMovementSpeed(0.48F);
            if(getTarget()==null) {
                PlayerEntity p=getWorld().getClosestPlayer(this,28.0D);
                if(p!=null && !p.isSpectator()) setTarget(p);
            }
        } else if (id.endsWith("scp_008") || id.endsWith("scp_035") || id.endsWith("scp_1048_a")) {
            if(abilityCooldown<=0) {
                abilityCooldown=60;
                for(PlayerEntity p:getWorld().getPlayers()) {
                    if(p.squaredDistanceTo(this)<9.0D) {
                        p.addStatusEffect(new StatusEffectInstance(
                            id.endsWith("scp_008")?StatusEffects.POISON:StatusEffects.WEAKNESS,100,0));
                    }
                }
            }
        } else if (id.endsWith("scp_096")) {
            PlayerEntity p=getWorld().getClosestPlayer(this,24.0D);
            if(p!=null && p.getRotationVec(1.0F).dotProduct(getPos().subtract(p.getCameraPosVec(1.0F)).normalize())>0.992D) {
                setMovementSpeed(0.72F);
                setTarget(p);
            }
        } else if (id.endsWith("scp_106")) {
            setMovementSpeed(0.29F);
        } else if (id.endsWith("scp_457")) {
            if(abilityCooldown<=0) {
                abilityCooldown=80;
                for(PlayerEntity p:getWorld().getPlayers()) if(p.squaredDistanceTo(this)<16.0D) p.setOnFireFor(3);
            }
        } else if (id.endsWith("scp_076") || id.endsWith("scp_3199") || id.endsWith("scp_966") || id.endsWith("scp_1507")) {
            setMovementSpeed(0.42F);
        }
    }

    @Override public boolean cannotDespawn() { return true; }
}
