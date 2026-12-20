package dev.scp.tycoon.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

/** First physical anomaly: SCP-173. It freezes while a player is watching it. */
public class Scp173Entity extends PathAwareEntity {
    public Scp173Entity(EntityType<? extends Scp173Entity> type, World world) {
        super(type, world);
        this.experiencePoints = 12;
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(1, new MeleeAttackGoal(this, 1.35D, true));
        this.goalSelector.add(4, new WanderAroundFarGoal(this, 0.8D));
        this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 12.0F));
        this.goalSelector.add(8, new LookAroundGoal(this));
    }

    @Override
    public void tick() {
        super.tick();
        if (this.getWorld().isClient) return;
        boolean watched = this.getWorld().getPlayers().stream().anyMatch(player ->
                !player.isSpectator() && player.squaredDistanceTo(this) < 24.0D * 24.0D
                && player.getRotationVec(1.0F).dotProduct(this.getPos().subtract(player.getCameraPosVec(1.0F)).normalize()) > 0.985D);
        if (watched) {
            this.getNavigation().stop();
            this.setVelocity(0.0D, this.getVelocity().y, 0.0D);
        } else if (this.getTarget() == null) {
            this.setMovementSpeed(0.42D);
        }
    }

    @Override
    public boolean cannotDespawn() { return true; }
}
