package dev.scp.tycoon.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

/** SCP-049 pursues nearby targets and attacks at close range. */
public class Scp049Entity extends ZombieEntity {
    public Scp049Entity(EntityType<? extends Scp049Entity> type, World world) { super(type, world); }
    @Override protected void initGoals() {
        this.goalSelector.add(1, new MeleeAttackGoal(this, 1.0D, true));
        this.goalSelector.add(4, new WanderAroundFarGoal(this, 0.65D));
        this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 14.0F));
    }
    @Override public boolean cannotDespawn() { return true; }
}
