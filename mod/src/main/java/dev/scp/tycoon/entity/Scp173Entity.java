package dev.scp.tycoon.entity;

import dev.scp.tycoon.ModBlocks;
import net.minecraft.block.Block;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.hit.HitResult;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

/**
 * SCP-173 is immobilized by direct human observation OR a working CCTV network.
 * A camera needs a nearby monitor and a powered Foundation generator.
 */
public class Scp173Entity extends ZombieEntity {
    private int cameraCheckCooldown = 0;
    private boolean cameraObserved = false;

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

    private boolean hasNearbyBlock(BlockPos center, Block block, int radius) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x*x + y*y + z*z > radius*radius) continue;
                    pos.set(center.getX() + x, center.getY() + y, center.getZ() + z);
                    if (this.getWorld().getBlockState(pos).isOf(block)) return true;
                }
            }
        }
        return false;
    }

    private boolean isCoveredByCctv() {
        BlockPos.Mutable camera = new BlockPos.Mutable();
        BlockPos center = this.getBlockPos();
        int radius = 16;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x*x + y*y + z*z > radius*radius) continue;
                    camera.set(center.getX() + x, center.getY() + y, center.getZ() + z);
                    if (!this.getWorld().getBlockState(camera).isOf(ModBlocks.CCTV_CAMERA)) continue;
                    BlockPos cameraPos = camera.toImmutable();
                    if (hasNearbyBlock(cameraPos, ModBlocks.CCTV_MONITOR, 12)
                            && hasNearbyBlock(cameraPos, ModBlocks.POWER_GENERATOR, 16)) {
                        var view = this.getWorld().raycast(new RaycastContext(
                                cameraPos.toCenterPos().add(0.0D, 0.51D, 0.0D), this.getPos().add(0.0D, 0.8D, 0.0D),
                                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
                        if (view.getType() == HitResult.Type.MISS) return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.getWorld().isClient) return;

        if (--cameraCheckCooldown <= 0) {
            cameraCheckCooldown = 10;
            cameraObserved = isCoveredByCctv();
        }

        boolean watchedByPlayer = this.getWorld().getPlayers().stream().anyMatch(player ->
                !player.isSpectator() && player.squaredDistanceTo(this) < 24.0D * 24.0D
                && player.getRotationVec(1.0F).dotProduct(this.getPos().subtract(player.getCameraPosVec(1.0F)).normalize()) > 0.985D);

        if (watchedByPlayer || cameraObserved) {
            this.getNavigation().stop();
            this.setVelocity(0.0D, this.getVelocity().y, 0.0D);
        } else if (this.getTarget() == null) {
            this.setMovementSpeed(0.42F);
        }
    }

    @Override
    public boolean cannotDespawn() { return true; }
}
