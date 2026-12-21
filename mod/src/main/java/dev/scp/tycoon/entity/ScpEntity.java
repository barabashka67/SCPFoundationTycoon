package dev.scp.tycoon.entity;

import dev.scp.tycoon.ModBlocks;
import dev.scp.tycoon.Scp;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.EnumSet;

/** Аномалия. Состояния: 0 доставка, 1 в камере, 2 прорыв, 3 дикая (найдена в мире). */
public class ScpEntity extends PathAwareEntity {
    public static final int ARRIVING = 0, CONTAINED = 1, BREACHED = 2, WILD = 3;
    private static final TrackedData<Integer> KIND = DataTracker.registerData(ScpEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> STATE = DataTracker.registerData(ScpEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> SCALE = DataTracker.registerData(ScpEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> CLS = DataTracker.registerData(ScpEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private boolean hasCell;
    private double cx, cy, cz;
    private BlockPos camera = BlockPos.ORIGIN;
    private boolean hasCamera;
    private int code = -1, unwatchedTicks, stuck;
    private boolean watchedCache;

    public ScpEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        this.setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttrs() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 60).add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 6).add(EntityAttributes.GENERIC_FOLLOW_RANGE, 40)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.8);
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        dataTracker.startTracking(KIND, 0); dataTracker.startTracking(STATE, WILD);
        dataTracker.startTracking(SCALE, 100); dataTracker.startTracking(CLS, 0);
    }

    // ---------- настройка ----------
    public void configure(int code, int baseKind, int cls, int scalePct, String label) {
        this.code = code;
        Scp b = Scp.base(baseKind);
        dataTracker.set(KIND, Scp.base(baseKind).ordinal()); dataTracker.set(CLS, cls); dataTracker.set(SCALE, scalePct);
        double hp = new double[]{40, 110, 220}[cls], dmg = new double[]{0, 9, 18}[cls];
        if (code < Scp.CUSTOM_BASE) { hp = b.hp; dmg = b.dmg; }
        getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(hp);
        getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(Math.max(1, dmg));
        getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(b.speed);
        setHealth((float) hp);
        setCustomName(Text.literal(label)); setCustomNameVisible(true);
    }

    public int getKind() { return dataTracker.get(KIND); }
    public Scp base() { return Scp.base(getKind()); }
    public int getState() { return dataTracker.get(STATE); }
    public void setState(int s) { dataTracker.set(STATE, s); }
    public int getCls() { return dataTracker.get(CLS); }
    public float getScalePct() { return dataTracker.get(SCALE) / 100f; }
    public boolean isBreached() { return getState() == BREACHED; }
    public int getCode() { return code; }

    public void assignCell(Vec3d center, BlockPos cameraPos) {
        hasCell = true; cx = center.x; cy = center.y; cz = center.z; camera = cameraPos; hasCamera = true;
    }
    public boolean hasCell() { return hasCell; }

    // ---------- ИИ ----------
    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(1, new GoToCell(this));
        goalSelector.add(2, new MeleeAttackGoal(this, 1.15, false));
        goalSelector.add(3, new PlayerAwareness(this));
        goalSelector.add(5, new WanderAroundFarGoal(this, 0.8) {
            @Override public boolean canStart() { return getState() >= BREACHED && getTarget() == null && super.canStart(); }
        });
        goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 8f));
        targetSelector.add(1, new ActiveTargetGoal<>(this, LivingEntity.class, 10, true, false, e -> shouldAttack(e)));
    }

    /**
     * Аномалии не игнорируют игроков: дикие объекты замечают, изучают и преследуют
     * нарушителей; агрессивные экземпляры сокращают дистанцию. SCP-096 переходит
     * в режим ярости, когда игрок смотрит ему в лицо.
     */
    static class PlayerAwareness extends Goal {
        private final ScpEntity entity;
        private PlayerEntity observed;
        PlayerAwareness(ScpEntity entity) {
            this.entity = entity;
            setControls(EnumSet.of(Control.LOOK, Control.MOVE));
        }
        @Override public boolean canStart() {
            if (entity.getState() != WILD && entity.getState() != BREACHED) return false;
            observed = entity.getWorld().getClosestPlayer(entity, 20.0);
            return observed != null && !observed.isSpectator() && !observed.isCreative();
        }
        @Override public boolean shouldContinue() {
            return observed != null && observed.isAlive()
                    && (entity.getState() == WILD || entity.getState() == BREACHED)
                    && entity.squaredDistanceTo(observed) < 24 * 24;
        }
        @Override public void stop() { observed = null; entity.getNavigation().stop(); }
        @Override public void tick() {
            if (observed == null) return;
            entity.getLookControl().lookAt(observed, 30.0f, 30.0f);
            // SCP-096 реагирует именно на зрительный контакт, а не на одно присутствие.
            if (entity.base() == Scp.S096 && entity.getState() == WILD && entity.age % 5 == 0) {
                Vec3d toFace = entity.getEyePos().subtract(observed.getEyePos()).normalize();
                if (observed.getRotationVec(1.0f).dotProduct(toFace) > 0.82 && observed.canSee(entity)) {
                    entity.breach();
                    entity.getNavigation().startMovingTo(observed, 1.35);
                    return;
                }
            }
            // Нейтральные SCP подходят изучить игрока, но не атакуют автоматически.
            // Агрессивные виды и объекты после прорыва идут за игроком.
            boolean aggressive = entity.getState() == BREACHED || entity.getCls() >= 1;
            if (entity.age % 12 == 0) {
                double distance = entity.squaredDistanceTo(observed);
                if (aggressive && distance > 3.5 * 3.5)
                    entity.getNavigation().startMovingTo(observed, 1.12);
                else if (!aggressive && distance > 5.0 * 5.0)
                    entity.getNavigation().startMovingTo(observed, 0.72);
                else if (distance <= 5.0 * 5.0)
                    entity.getNavigation().stop();
            }
        }
    }

    private boolean shouldAttack(LivingEntity e) {
        int st = getState();
        boolean hostile = st == BREACHED || (st == WILD && getCls() >= 1);
        if (!hostile) return false;
        if (e instanceof PlayerEntity p) return !p.isCreative() && !p.isSpectator();
        return e instanceof StaffEntity;
    }

    static class GoToCell extends Goal {
        final ScpEntity e;
        GoToCell(ScpEntity e) { this.e = e; setControls(EnumSet.of(Control.MOVE)); }
        @Override public boolean canStart() { return e.getState() == ARRIVING && e.hasCell; }
        @Override public boolean shouldContinue() { return canStart(); }
        @Override public void tick() {
            if (e.age % 10 == 0) e.getNavigation().startMovingTo(e.cx, e.cy, e.cz, 1.0);
            double d = e.squaredDistanceTo(e.cx, e.cy, e.cz);
            if (d < 100 || ++e.stuck > 900) e.finishArrival();
        }
    }

    public void finishArrival() {
        if (!(getWorld() instanceof ServerWorld sw)) return;
        getNavigation().stop();
        refreshPositionAndAngles(cx, cy, cz, getYaw(), 0);
        setVelocity(Vec3d.ZERO);
        setState(CONTAINED); stuck = 0;
        sw.spawnParticles(ParticleTypes.POOF, cx, cy + 0.5, cz, 20, 0.4, 0.6, 0.4, 0.02);
        for (ServerPlayerEntity p : sw.getPlayers()) p.sendMessage(Text.literal("§a" + getCustomName().getString() + " помещён в камеру содержания."), false);
    }

    public void recontain() {
        if (!(getWorld() instanceof ServerWorld sw) || !hasCell) return;
        setTarget(null); setHealth(getMaxHealth()); finishArrival();
    }

    public void breach() {
        setState(BREACHED);
        if (getWorld() instanceof ServerWorld sw) {
            sw.spawnParticles(ParticleTypes.EXPLOSION, getX(), getY() + 1, getZ(), 3, 0.5, 0.5, 0.5, 0.0);
            for (ServerPlayerEntity p : sw.getPlayers()) p.sendMessage(Text.literal("§c⚠ ПРОРЫВ: " + getCustomName().getString() + " на свободе!"), false);
        }
    }

    // ---------- наблюдение (SCP-173 и т.п.) ----------
    private boolean computeWatched() {
        if (getState() == CONTAINED && hasCamera && getWorld().getBlockState(camera).isOf(ModBlocks.SECURITY_CAMERA)) return true;
        for (PlayerEntity p : getWorld().getPlayers()) {
            if (p.isSpectator() || p.squaredDistanceTo(this) > 64 * 64) continue;
            Vec3d to = getEyePos().subtract(p.getEyePos());
            if (to.lengthSquared() < 0.01) return true;
            if (p.getRotationVec(1f).dotProduct(to.normalize()) > 0.55 && p.canSee(this)) return true;
        }
        return false;
    }

    public boolean isWatched() { return watchedCache; }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || (base().needsWatch && watchedCache);
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!getWorld().isClient && (getState() == BREACHED) && getHealth() - amount <= getMaxHealth() * 0.2f && hasCell) {
            recontain();
            return false;
        }
        if (getState() == CONTAINED || getState() == ARRIVING) return source.isOf(net.minecraft.entity.damage.DamageTypes.GENERIC_KILL) && super.damage(source, amount);
        return super.damage(source, amount);
    }

    @Override
    public void tick() {
        if (!getWorld().isClient && age % 2 == 0) watchedCache = computeWatched();
        super.tick();
        if (getWorld().isClient) {
            if (base() == Scp.S457 && random.nextInt(2) == 0)
                getWorld().addParticle(ParticleTypes.FLAME, getX() + (random.nextDouble() - 0.5) * 0.6, getY() + random.nextDouble() * 1.8, getZ() + (random.nextDouble() - 0.5) * 0.6, 0, 0.02, 0);
            return;
        }
        int st = getState();
        runAnomalyBehavior(st);
        if ((st == ARRIVING || st == WILD) && age % 20 == 0)
            addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 40, 0, false, false));
        if (st == CONTAINED && hasCell) {
            if (age % 20 == 0 && squaredDistanceTo(cx, cy, cz) > 9) refreshPositionAndAngles(cx, cy, cz, getYaw(), 0);
            // камера сломана — объект, которому нужен надзор, прорывается
            if (base().needsWatch) {
                if (!watchedCache) { if (++unwatchedTicks > 200) { unwatchedTicks = 0; breach(); } } else unwatchedTicks = 0;
            }
        }
        if (st == BREACHED && hasCell && age % 200 == 0 && squaredDistanceTo(cx, cy, cz) > 90 * 90) recontain();
    }

    /**
     * Индивидуальные способности встроенных аномалий.
     * Эффекты серверные и ограничены радиусом/частотой, чтобы не нагружать каждый тик.
     */
    private void runAnomalyBehavior(int state) {
        if (!(getWorld() instanceof ServerWorld world)) return;
        boolean active = state == WILD || state == BREACHED;
        if (base() == Scp.S682 && state != CONTAINED && age % 100 == 0 && getHealth() < getMaxHealth())
            heal(2.0f);
        if (age % 40 != 0) return;
        if (base() == Scp.S999) {
            for (PlayerEntity p : world.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(6),
                    e -> e.isAlive() && !e.isSpectator())) {
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 0, true, true));
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 100, 0, true, true));
            }
        } else if (base() == Scp.S131) {
            for (PlayerEntity p : world.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(10),
                    e -> e.isAlive() && !e.isSpectator()))
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 80, 0, true, false));
        } else if (active && base() == Scp.S049) {
            for (PlayerEntity p : world.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(3),
                    e -> e.isAlive() && !e.isCreative() && !e.isSpectator()))
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 80, 0, true, true));
        } else if (active && base() == Scp.S035) {
            for (PlayerEntity p : world.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(5),
                    e -> e.isAlive() && !e.isCreative() && !e.isSpectator()))
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 80, 0, true, true));
        } else if (active && base() == Scp.S939) {
            for (PlayerEntity p : world.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(4),
                    e -> e.isAlive() && !e.isCreative() && !e.isSpectator()))
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 40, 0, true, true));
        } else if (active && base() == Scp.S106) {
            for (PlayerEntity p : world.getEntitiesByClass(PlayerEntity.class, getBoundingBox().expand(4),
                    e -> e.isAlive() && !e.isCreative() && !e.isSpectator()))
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 80, 1, true, true));
        }
    }

    @Override
    public boolean tryAttack(net.minecraft.entity.Entity target) {
        boolean ok = super.tryAttack(target);
        if (ok && base() == Scp.S457) target.setOnFireFor(4);
        return ok;
    }

    @Override public boolean canImmediatelyDespawn(double distanceSquared) { return false; }
    @Override public boolean isPushable() { return getState() != CONTAINED; }
    @Override public boolean cannotDespawn() { return true; }

    @Override
    public void writeCustomDataToNbt(NbtCompound n) {
        super.writeCustomDataToNbt(n);
        n.putInt("kind", getKind()); n.putInt("state", getState()); n.putInt("scale", dataTracker.get(SCALE)); n.putInt("cls", getCls());
        n.putInt("code", code); n.putBoolean("hasCell", hasCell); n.putDouble("cx", cx); n.putDouble("cy", cy); n.putDouble("cz", cz);
        n.putBoolean("hasCam", hasCamera); n.putInt("camx", camera.getX()); n.putInt("camy", camera.getY()); n.putInt("camz", camera.getZ());
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound n) {
        super.readCustomDataFromNbt(n);
        dataTracker.set(KIND, n.getInt("kind")); dataTracker.set(STATE, n.getInt("state"));
        dataTracker.set(SCALE, n.getInt("scale") == 0 ? 100 : n.getInt("scale")); dataTracker.set(CLS, n.getInt("cls"));
        code = n.getInt("code"); hasCell = n.getBoolean("hasCell"); cx = n.getDouble("cx"); cy = n.getDouble("cy"); cz = n.getDouble("cz");
        hasCamera = n.getBoolean("hasCam"); camera = new BlockPos(n.getInt("camx"), n.getInt("camy"), n.getInt("camz"));
        if (hasCustomName()) setCustomNameVisible(true);
    }
}
