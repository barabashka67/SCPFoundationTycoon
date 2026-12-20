package dev.scp.tycoon.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

/** Single-player Foundation personnel. Guards defend the site; scientists and Class-D wander safely. */
public class FoundationNpcEntity extends ZombieEntity {
    public FoundationNpcEntity(EntityType<? extends FoundationNpcEntity> type, World world) {
        super(type, world);
        this.setCanPickUpLoot(false);
        this.experiencePoints = 0;
    }

    private boolean isGuard() {
        return this.getType() == ModEntities.GUARD;
    }

    @Override
    protected void initGoals() {
        if (isGuard()) {
            this.goalSelector.add(1, new MeleeAttackGoal(this, 1.15D, true));
            this.targetSelector.add(1, new ActiveTargetGoal<>(this, Scp173Entity.class, true));
            this.targetSelector.add(2, new ActiveTargetGoal<>(this, Scp049Entity.class, true));
            this.targetSelector.add(3, new ActiveTargetGoal<>(this, Scp096Entity.class, true));
        }
        this.goalSelector.add(6, new WanderAroundFarGoal(this, isGuard() ? 0.75D : 0.55D));
        this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 10.0F));
        this.goalSelector.add(8, new LookAroundGoal(this));
    }

    @Override
    protected boolean burnsInDaylight() { return false; }

    @Override
    public boolean cannotDespawn() { return true; }
}
