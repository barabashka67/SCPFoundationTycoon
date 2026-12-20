package dev.scp.tycoon.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import dev.scp.tycoon.FoundationData;
import dev.scp.tycoon.FoundationState;
import dev.scp.tycoon.Net;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

/** Single-player Foundation personnel. Guards defend the site; scientists and Class-D wander safely. */
public class FoundationNpcEntity extends ZombieEntity {
    private boolean mtfMember = false;
    private boolean mtfLeader = false;

    public void setMtfMember(boolean value, boolean leader) { this.mtfMember = value; this.mtfLeader = leader; }
    public boolean isMtfMember() { return mtfMember; }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putBoolean("MtfMember", mtfMember);
        nbt.putBoolean("MtfLeader", mtfLeader);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        mtfMember = nbt.getBoolean("MtfMember");
        mtfLeader = nbt.getBoolean("MtfLeader");
    }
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
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (this.getWorld().isClient || !(this.getWorld() instanceof ServerWorld world)) return;
        if (world.getServer().getPlayerManager().getPlayerList().isEmpty()) return;
        ServerPlayerEntity owner = world.getServer().getPlayerManager().getPlayerList().get(0);
        FoundationState state = FoundationState.get(world.getServer());
        FoundationData data = state.of(owner.getUuid());
        if (this.getType() == ModEntities.CLASS_D) {
            data.dclass = Math.max(0, data.dclass - 1);
            data.dclassDead++;
            data.log("Погиб сотрудник класса-D. Требуется пополнение персонала.");
        } else if (mtfMember) {
            if (mtfLeader) {
                data.mtf = Math.max(0, data.mtf - 1);
                data.log("Потерян командир группы МОГ. Отряд выведен из строя.");
            }
        } else {
            data.staff = Math.max(0, data.staff - 1);
            data.log("Погиб сотрудник Фонда. Требуется набор замены.");
        }
        state.markDirty();
        Net.sendState(owner, data, -1);
    }

    @Override
    public boolean cannotDespawn() { return true; }
}
