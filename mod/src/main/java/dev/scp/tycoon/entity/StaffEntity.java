package dev.scp.tycoon.entity;

import dev.scp.tycoon.FoundationData;
import dev.scp.tycoon.FoundationState;
import dev.scp.tycoon.WorldOps;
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
    public static final int SCIENTIST = 0, GUARD = 1, DCLASS = 2, MTF = 3, ENGINEER = 4;
    private static final TrackedData<Integer> ROLE = DataTracker.registerData(StaffEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private UUID owner, escortOf;
    private boolean temp;
    private int life;
    private BlockPos constructionSite;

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
    public UUID getOwner() { return owner; }
    public void beginEscort(UUID target) { this.escortOf = target; this.temp = true; this.life = 0; }
    public void cancelEscort() { this.escortOf = null; this.temp = false; this.life = 0; }
    public void assignConstruction(BlockPos site) { this.constructionSite = site.toImmutable(); this.temp = true; this.life = 0; }
    public boolean isConstructionWorker() { return constructionSite != null; }

    public void setup(int role, UUID owner, BlockPos home, boolean temp, UUID escortOf) {
        dataTracker.set(ROLE, role); this.owner = owner; this.temp = temp; this.escortOf = escortOf;
        if (home != null) setPositionTarget(home, 38);
        double hp = switch (role) { case GUARD -> 30; case MTF -> 50; default -> 20; };
        double dmg = switch (role) { case GUARD -> 5; case MTF -> 9; default -> 1; };
        getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(hp);
        getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(dmg);
        setHealth((float) hp);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(1, new FleeEntityGoal<>(this, ScpEntity.class, 14f, 1.0, 1.35, e -> e instanceof ScpEntity s && s.isBreached() && getRole() != GUARD && getRole() != MTF));
        goalSelector.add(2, new MeleeAttackGoal(this, 1.2, false) {
            @Override public boolean canStart() {
                return (getRole() == GUARD || getRole() == MTF || (getRole() == DCLASS && dClassEventActive(2))) && super.canStart();
            }
        });
        goalSelector.add(3, new BuilderGoal(this));
        goalSelector.add(4, new Escort(this));
        goalSelector.add(5, new ClassDGoal(this));
        goalSelector.add(6, new JobRoutine(this));
        goalSelector.add(7, new WanderAroundFarGoal(this, 0.7));
        goalSelector.add(8, new LookAtEntityGoal(this, PlayerEntity.class, 8f));
        goalSelector.add(9, new LookAroundGoal(this));
        targetSelector.add(1, new ActiveTargetGoal<>(this, ScpEntity.class, 10, false, false,
                e -> e instanceof ScpEntity s && s.isBreached() && (getRole() == GUARD || getRole() == MTF)));
        targetSelector.add(2, new ActiveTargetGoal<>(this, StaffEntity.class, 12, false, false,
                e -> e instanceof StaffEntity other && owner != null && owner.equals(other.owner)
                        && ((getRole() == DCLASS && dClassEventActive(2) && (other.getRole() == GUARD || other.getRole() == MTF))
                        || ((getRole() == GUARD || getRole() == MTF) && other.getRole() == DCLASS && dClassEventActive(2)))));
    }

    private boolean dClassEventActive(int event) {
        if (owner == null || !(getWorld() instanceof ServerWorld sw)) return false;
        return FoundationState.get(sw.getServer()).of(owner).dclassEvent == event;
    }

    static class ClassDGoal extends Goal {
        private final StaffEntity e;
        ClassDGoal(StaffEntity e) { this.e = e; setControls(EnumSet.of(Control.MOVE)); }
        @Override public boolean canStart() { return !e.temp && e.getRole() == DCLASS && e.owner != null && e.getWorld() instanceof ServerWorld; }
        @Override public boolean shouldContinue() { return canStart(); }
        @Override public void tick() {
            if (e.age % 160 != 0 || !(e.getWorld() instanceof ServerWorld sw)) return;
            FoundationData d = FoundationState.get(sw.getServer()).of(e.owner);
            if (!d.baseBuilt || !d.has(0)) return;
            BlockPos o = WorldOps.baseOrigin(d);
            if (d.dclassEscapeActive()) {
                int x = o.getX() + (e.getRandom().nextBoolean() ? 0 : -4);
                int z = o.getZ() + 48 + e.getRandom().nextInt(8);
                e.getNavigation().startMovingTo(x + 0.5, o.getY() + 1, z + 0.5, 1.12);
                return;
            }
            int x = o.getX() - 27 + e.getRandom().nextInt(13) - 6;
            int z = o.getZ() - 1 + e.getRandom().nextInt(17) - 8;
            e.getNavigation().startMovingTo(x + 0.5, o.getY() + 1, z + 0.5, 0.72);
        }
    }

    /** Маршруты персонала: учёные и инженеры идут к рабочим зонам, охрана патрулирует. */
    static class JobRoutine extends Goal {
        private final StaffEntity e;
        private BlockPos destination;
        private int nextMove;
        JobRoutine(StaffEntity e) { this.e = e; setControls(EnumSet.of(Control.MOVE)); }

        @Override public boolean canStart() {
            int role = e.getRole();
            if (e.temp || role == DCLASS || role < SCIENTIST || role > ENGINEER) return false;
            return e.age % 40 == 0;
        }
        @Override public boolean shouldContinue() {
            return !e.temp && (e.getRole() == SCIENTIST || e.getRole() == ENGINEER
                    || e.getRole() == GUARD || e.getRole() == MTF);
        }
        @Override public void start() { nextMove = 0; }
        @Override public void tick() {
            if (!(e.getWorld() instanceof ServerWorld) || e.age < nextMove) return;
            BlockPos home = e.getPositionTarget();
            int role = e.getRole();
            FoundationData data = e.owner == null ? null : FoundationState.get(((ServerWorld)e.getWorld()).getServer()).of(e.owner);
            if (role == SCIENTIST) destination = data != null && data.has(1) ? home.add(29, 1, -4) : home.add(0, 1, -10);
            else if (role == ENGINEER) destination = data != null && data.has(7) ? home.add(-12, 1, -6) : home.add(0, 1, -10);
            else if (role == GUARD || role == MTF) {
                int x = e.getRandom().nextInt(61) - 30;
                int z = e.getRandom().nextInt(61) - 30;
                destination = home.add(x, 1, z);                            // обход внутренних коридоров
            }
            if (destination != null) {
                e.getNavigation().startMovingTo(destination.getX() + 0.5, destination.getY(), destination.getZ() + 0.5,
                        role == MTF ? 1.0 : 0.82);
                nextMove = e.age + (role == GUARD || role == MTF ? 160 : 240);
            }
        }
    }

    static class BuilderGoal extends Goal {
        private final StaffEntity e;
        BuilderGoal(StaffEntity e) { this.e = e; setControls(EnumSet.of(Control.MOVE)); }
        @Override public boolean canStart() { return e.constructionSite != null && e.isAlive(); }
        @Override public boolean shouldContinue() { return e.constructionSite != null && e.isAlive(); }
        @Override public void tick() { if (e.age % 20 == 0 && e.constructionSite != null) e.getNavigation().startMovingTo(e.constructionSite.getX() + 0.5, e.constructionSite.getY(), e.constructionSite.getZ() + 0.5, 0.9); }
    }

    static class Escort extends Goal {
        final StaffEntity e;
        Escort(StaffEntity e) { this.e = e; setControls(EnumSet.of(Control.MOVE)); }
        private PathAwareEntity target() {
            if (e.escortOf == null || !(e.getWorld() instanceof ServerWorld sw)) return null;
            return sw.getEntity(e.escortOf) instanceof PathAwareEntity target ? target : null;
        }
        @Override public boolean canStart() { return e.temp && target() != null; }
        @Override public void tick() {
            PathAwareEntity target = target();
            if (target != null && e.age % 10 == 0) e.getNavigation().startMovingTo(target, 1.15);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!getWorld().isClient && temp) {
            life++;
            if (getRole() == DCLASS && escortOf != null && owner != null && getWorld() instanceof ServerWorld world) {
                var targetEntity = world.getEntity(escortOf);
                if (targetEntity instanceof ScpEntity anomaly && anomaly.getState() == ScpEntity.CONTAINED
                        && squaredDistanceTo(anomaly) < 3.0 * 3.0) {
                    dev.scp.tycoon.WorldOps.completeExperiment(world, owner, anomaly, this);
                    return;
                }
            }
            if (constructionSite != null) { if (life > 6000) discard(); return; }
            boolean done = false;
            if (escortOf != null && getWorld() instanceof ServerWorld sw) {
                var t = sw.getEntity(escortOf);
                if (t instanceof ScpEntity s) done = s.getState() != ScpEntity.ARRIVING && squaredDistanceTo(s) < 9.0;
                else if (t instanceof StaffEntity staff) done = !staff.isAlive();
                else done = true;
            }
            if (done || life > 3000) discard();
        }
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (!getWorld().isClient && owner != null && getWorld() instanceof ServerWorld sw) {
            FoundationState st = FoundationState.get(sw.getServer());
            FoundationData d = st.of(owner);
            if (temp && getRole() == DCLASS) {
                d.dclassDead++;
                d.log("ПРОЦЕДУРА ПРЕРВАНА: испытуемый Класса-D погиб по пути к камере.");
                st.markDirty();
                return;
            }
            if (temp) return;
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
        n.putInt("role", getRole()); n.putBoolean("temp", temp);
        if (constructionSite != null) { n.putInt("buildX", constructionSite.getX()); n.putInt("buildY", constructionSite.getY()); n.putInt("buildZ", constructionSite.getZ()); }
        if (owner != null) n.putUuid("owner", owner);
        if (escortOf != null) n.putUuid("escort", escortOf);
        BlockPos h = getPositionTarget(); n.putInt("hx", h.getX()); n.putInt("hy", h.getY()); n.putInt("hz", h.getZ());
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound n) {
        super.readCustomDataFromNbt(n);
        dataTracker.set(ROLE, n.getInt("role")); temp = n.getBoolean("temp");
        owner = n.containsUuid("owner") ? n.getUuid("owner") : null;
        escortOf = n.containsUuid("escort") ? n.getUuid("escort") : null;
        constructionSite = n.contains("buildX") ? new BlockPos(n.getInt("buildX"), n.getInt("buildY"), n.getInt("buildZ")) : null;
        if (n.contains("hx")) setPositionTarget(new BlockPos(n.getInt("hx"), n.getInt("hy"), n.getInt("hz")), 38);
    }
}
