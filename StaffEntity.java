package dev.scp.tycoon.entity;

import dev.scp.tycoon.FoundationData;
import dev.scp.tycoon.FoundationState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.EnumSet;
import java.util.UUID;

/** Сотрудники Фонда. Роли: 0 учёный, 1 охранник, 2 Класс-D, 3 МОГ, 4 инженер. */
public class StaffEntity extends PathAwareEntity {
    public static final int SCIENTIST = 0, GUARD = 1, DCLASS = 2, MTF = 3, ENGINEER = 4, BUILDER = 5, CHAOS = 6;
    private static final TrackedData<Integer> ROLE = DataTracker.registerData(StaffEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private UUID owner, escortOf;
    private boolean temp;
    private int life, descend;
    private net.minecraft.util.math.Vec3d descendTo;
    public boolean busy, rioter;

    public StaffEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        this.setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttrs() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 20).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.26)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 4).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32);
    }

    @Override
    protected void initDataTracker() { super.initDataTracker(); dataTracker.startTracking(ROLE, 0); }

    public int getRole() { return dataTracker.get(ROLE); }
    public boolean isTemp() { return temp; }

    /** Через ticks тиков сотрудник «спускается» на лифте в подземную часть базы. */
    public void descendLater(int ticks, net.minecraft.util.math.Vec3d to, BlockPos home) {
        descend = ticks; descendTo = to; if (home != null) setPositionTarget(home, 60);
    }

    public void setRioter(boolean on) {
        rioter = on;
        getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(on ? 3 : 1);
        if (!on) { setTarget(null); setHealth(getMaxHealth()); }
    }
    public UUID getOwner() { return owner; }

    public void setup(int role, UUID owner, BlockPos home, boolean temp, UUID escortOf) {
        dataTracker.set(ROLE, role); this.owner = owner; this.temp = temp; this.escortOf = escortOf;
        if (home != null) setPositionTarget(home, 60);
        double hp = switch (role) { case GUARD -> 30; case MTF -> 50; case CHAOS -> 28; default -> 20; };
        double dmg = switch (role) { case GUARD -> 5; case MTF -> 9; case CHAOS -> 4; default -> 1; };
        getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(hp);
        getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(dmg);
        setHealth((float) hp);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(1, new FleeEntityGoal<>(this, ScpEntity.class, 14f, 1.0, 1.35, e -> e instanceof ScpEntity s && s.isBreached() && getRole() != GUARD && getRole() != MTF));
        goalSelector.add(2, new MeleeAttackGoal(this, 1.2, false) {
            @Override public boolean canStart() { return (getRole() == GUARD || getRole() == MTF || getRole() == CHAOS || rioter) && super.canStart(); }
        });
        goalSelector.add(3, new Escort(this));
        goalSelector.add(5, new WanderAroundFarGoal(this, 0.7));
        goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8f));
        goalSelector.add(7, new LookAroundGoal(this));
        targetSelector.add(1, new ActiveTargetGoal<>(this, ScpEntity.class, 10, false, false,
                e -> e instanceof ScpEntity s && s.isBreached() && (getRole() == GUARD || getRole() == MTF)));
        targetSelector.add(2, new ActiveTargetGoal<>(this, StaffEntity.class, 6, false, false,
                e -> e instanceof StaffEntity s && (s.rioter || s.getRole() == CHAOS) && (getRole() == GUARD || getRole() == MTF)));
        goalSelector.add(1, new FleeEntityGoal<>(this, StaffEntity.class, 10f, 1.0, 1.3, e -> e instanceof StaffEntity s && s.getRole() == CHAOS && getRole() != GUARD && getRole() != MTF && getRole() != CHAOS));
        targetSelector.add(2, new ActiveTargetGoal<>(this, LivingEntity.class, 5, true, false,
                e -> getRole() == CHAOS && (e instanceof PlayerEntity p && !p.isCreative() || e instanceof StaffEntity s && s.getRole() != CHAOS)));
        targetSelector.add(3, new ActiveTargetGoal<>(this, LivingEntity.class, 5, true, false,
                e -> rioter && (e instanceof PlayerEntity p && !p.isCreative() || e instanceof StaffEntity s && s.getRole() != DCLASS)));
    }

    static class Escort extends Goal {
        final StaffEntity e;
        Escort(StaffEntity e) { this.e = e; setControls(EnumSet.of(Control.MOVE)); }
        private ScpEntity target() {
            if (e.escortOf == null || !(e.getWorld() instanceof ServerWorld sw)) return null;
            return sw.getEntity(e.escortOf) instanceof ScpEntity s ? s : null;
        }
        @Override public boolean canStart() { return e.temp && target() != null; }
        @Override public void tick() {
            ScpEntity s = target();
            if (s != null && e.age % 10 == 0) e.getNavigation().startMovingTo(s, 1.15);
        }
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!getWorld().isClient && rioter && getHealth() - amount < getMaxHealth() * 0.3f) { setRioter(false); return false; }
        return super.damage(source, amount);
    }

    @Override
    public void tickMovement() {
        tickHandSwing(); // иначе взмахи рук (записи врача, охрана) не анимируются
        super.tickMovement();
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient && descend > 0 && --descend == 0 && descendTo != null) {
            if (getWorld() instanceof ServerWorld sw) sw.spawnParticles(net.minecraft.particle.ParticleTypes.POOF, getX(), getY() + 1, getZ(), 12, 0.3, 0.5, 0.3, 0.02);
            refreshPositionAndAngles(descendTo.x + random.nextInt(5) - 2, descendTo.y, descendTo.z + random.nextInt(3), getYaw(), 0);
        }
        if (!getWorld().isClient && temp) {
            life++;
            boolean done = false;
            if (escortOf != null && getWorld() instanceof ServerWorld sw) {
                var t = sw.getEntity(escortOf);
                done = !(t instanceof ScpEntity s) || s.getState() != ScpEntity.ARRIVING;
            }
            if (done || life > 3000) discard();
        }
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (!getWorld().isClient && !temp && !busy && owner != null && getWorld() instanceof ServerWorld sw) {
            FoundationState st = FoundationState.get(sw.getServer());
            FoundationData d = st.of(owner);
            switch (getRole()) {
                case SCIENTIST -> d.scientists = Math.max(0, d.scientists - 1);
                case ENGINEER -> d.engineers = Math.max(0, d.engineers - 1);
                case DCLASS -> { d.dclass = Math.max(0, d.dclass - 1); d.dclassDead++; }
                case MTF -> { /* отряд из 2 бойцов: считаем потерю при гибели обоих в reconcile */ }
                default -> { }
            }
            st.markDirty();
        }
    }

    @Override public boolean canImmediatelyDespawn(double d) { return false; }
    @Override public boolean cannotDespawn() { return true; }

    @Override
    public void writeCustomDataToNbt(NbtCompound n) {
        super.writeCustomDataToNbt(n);
        n.putInt("role", getRole()); n.putBoolean("temp", temp); n.putBoolean("rioter", rioter);
        if (owner != null) n.putUuid("owner", owner);
        if (escortOf != null) n.putUuid("escort", escortOf);
        BlockPos h = getPositionTarget(); n.putInt("hx", h.getX()); n.putInt("hy", h.getY()); n.putInt("hz", h.getZ());
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound n) {
        super.readCustomDataFromNbt(n);
        dataTracker.set(ROLE, n.getInt("role")); temp = n.getBoolean("temp"); rioter = n.getBoolean("rioter");
        owner = n.containsUuid("owner") ? n.getUuid("owner") : null;
        escortOf = n.containsUuid("escort") ? n.getUuid("escort") : null;
        if (n.contains("hx")) setPositionTarget(new BlockPos(n.getInt("hx"), n.getInt("hy"), n.getInt("hz")), 60);
    }
}
