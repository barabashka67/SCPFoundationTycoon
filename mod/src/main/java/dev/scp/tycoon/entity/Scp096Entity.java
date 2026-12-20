package dev.scp.tycoon.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

/** SCP-096 remains passive until a player looks directly at its face. */
public class Scp096Entity extends ZombieEntity {
    private boolean enraged;
    public Scp096Entity(EntityType<? extends Scp096Entity> type, World world) { super(type, world); }
    @Override protected void initGoals() {
        this.goalSelector.add(1, new MeleeAttackGoal(this, 1.55D, true));
        this.goalSelector.add(5, new WanderAroundFarGoal(this, 0.45D));
        this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 18.0F));
    }
    @Override public void tick() {
        super.tick();
        if (getWorld().isClient) return;
        boolean seen = getWorld().getPlayers().stream().anyMatch(p -> !p.isSpectator()
                && p.squaredDistanceTo(this) < 30.0D * 30.0D
                && p.getRotationVec(1.0F).dotProduct(getPos().subtract(p.getCameraPosVec(1.0F)).normalize()) > 0.992D);
        if (seen) enraged = true;
        if (!enraged) {
            getNavigation().stop();
            setVelocity(0.0D, getVelocity().y, 0.0D);
        } else {
            setMovementSpeed(0.72F);
            if (getTarget() == null) {
                PlayerEntity nearest = getWorld().getClosestPlayer(this, 48.0D);
                if (nearest != null) setTarget(nearest);
            }
        }
    }
    @Override public boolean cannotDespawn() { return true; }
}
