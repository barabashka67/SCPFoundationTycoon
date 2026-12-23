package dev.scp.tycoon.entity;

import dev.scp.tycoon.Events;
import dev.scp.tycoon.ModBlocks;
import dev.scp.tycoon.Scp;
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
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.EnumSet;

/** Аномалия. Состояния: 0 доставка, 1 в камере, 2 прорыв, 3 дикая (найдена в мире). */
public class ScpEntity extends PathAwareEntity {
    public static final int ARRIVING = 0, CONTAINED = 1, BREACHED = 2, WILD = 3, ARENA = 4, DEFEATED = 5;
    private static final TrackedData<Integer> KIND = DataTracker.registerData(ScpEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> STATE = DataTracker.registerData(ScpEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> SCALE = DataTracker.registerData(ScpEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> CLS = DataTracker.registerData(ScpEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private boolean hasCell, hasCamera, hasLift;
    private double cx, cy, cz, ltx, lty, ltz, lbx, lby, lbz;
    private BlockPos camera = BlockPos.ORIGIN;
    private int code = -1, cellIndex = -1, unwatchedTicks, stuck, reactCd;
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

    public void configure(int code, int baseKind, int cls, int scalePct, String label) {
        this.code = code;
        Scp b = Scp.base(baseKind);
        dataTracker.set(KIND, b.ordinal()); dataTracker.set(CLS, cls); dataTracker.set(SCALE, scalePct);
        double hp = new double[]{40, 110, 220}[cls], dmg = new double[]{0, 9, 18}[cls];
        if (code < Scp.CUSTOM_BASE) { hp = b.hp; dmg = b.dmg; }
        getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(hp);
        getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE).setBaseValue(Math.max(3, dmg));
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
    public int getCellIndex() { return cellIndex; }

    public void assignCell(int index, Vec3d center, BlockPos cameraPos, Vec3d liftTop, Vec3d liftBottom) {
        cellIndex = index; hasCell = true; cx = center.x; cy = center.y; cz = center.z; camera = cameraPos; hasCamera = true;
        if (liftTop != null && liftBottom != null) { hasLift = true; ltx = liftTop.x; lty = liftTop.y; ltz = liftTop.z; lbx = liftBottom.x; lby = liftBottom.y; lbz = liftBottom.z; }
    }
    public boolean hasCell() { return hasCell; }

    // ---------- ИИ ----------
    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(1, new GoToCell(this));
        goalSelector.add(2, new MeleeAttackGoal(this, 1.15, false));
        goalSelector.add(5, new WanderAroundFarGoal(this, 0.8) {
            @Override public boolean canStart() { return getState() >= BREACHED && getTarget() == null && super.canStart(); }
        });
        goalSelector.add(6, new LookAtEntityGoal(this, PlayerEntity.class, 10f));
        targetSelector.add(1, new ActiveTargetGoal<>(this, LivingEntity.class, 10, true, false, e -> shouldAttack(e)));
    }

    private boolean shouldAttack(LivingEntity e) {
        int st = getState();
        if (st == ARENA) return e instanceof ScpEntity o && o != this && o.getState() == ARENA;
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
            e.stuck++;
            boolean above = e.hasLift && e.getY() > e.cy + 6;
            double tx = above ? e.ltx : e.cx, ty = above ? e.lty : e.cy, tz = above ? e.ltz : e.cz;
            if (e.age % 10 == 0) e.getNavigation().startMovingTo(tx, ty, tz, 1.0);
            double d = e.squaredDistanceTo(tx, ty, tz);
            if (above) {
                if (d < 16 || e.stuck > 500) {
                    e.refreshPositionAndAngles(e.lbx, e.lby, e.lbz, e.getYaw(), 0); e.getNavigation().stop(); e.stuck = 0;
                    if (e.getWorld() instanceof ServerWorld sw) sw.spawnParticles(ParticleTypes.POOF, e.lbx, e.lby + 0.5, e.lbz, 15, 0.4, 0.6, 0.4, 0.02);
                }
            } else if (d < 110 || e.stuck > 900) e.finishArrival();
        }
    }

    public void finishArrival() {
        if (!(getWorld() instanceof ServerWorld sw)) return;
        getNavigation().stop();
        refreshPositionAndAngles(cx, cy, cz, getYaw(), 0);
        setVelocity(Vec3d.ZERO);
        setState(CONTAINED); stuck = 0; setTarget(null);
        sw.spawnParticles(ParticleTypes.POOF, cx, cy + 0.5, cz, 20, 0.4, 0.6, 0.4, 0.02);
        for (ServerPlayerEntity p : sw.getPlayers()) p.sendMessage(Text.literal("§a" + getCustomName().getString() + " помещён в камеру содержания."), false);
        WorldOps.onContained(sw, cellIndex, code);
    }

    public void recontain() {
        if (!(getWorld() instanceof ServerWorld) || !hasCell) return;
        setTarget(null); setHealth(getMaxHealth()); finishArrival();
    }

    public void breach() {
        setState(BREACHED);
        if (getWorld() instanceof ServerWorld sw) {
            sw.spawnParticles(ParticleTypes.EXPLOSION, getX(), getY() + 1, getZ(), 3, 0.5, 0.5, 0.5, 0.0);
            for (ServerPlayerEntity p : sw.getPlayers()) p.sendMessage(Text.literal("§c⚠ ПРОРЫВ: " + getCustomName().getString() + " на свободе!"), false);
            WorldOps.onBreached(sw, cellIndex, code);
        }
    }

    // ---------- наблюдение ----------
    private boolean computeWatched() {
        if (!Events.POWER_OUT && getState() == CONTAINED && hasCamera && getWorld().getBlockState(camera).isOf(ModBlocks.SECURITY_CAMERA)) return true;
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
    protected boolean isImmobile() { return super.isImmobile() || getState() == DEFEATED || (base().needsWatch && watchedCache && getState() != ARENA); }

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (!getWorld().isClient && getState() == ARENA && getHealth() - amount <= getMaxHealth() * 0.2f) { setState(DEFEATED); setTarget(null); setHealth(getMaxHealth() * 0.2f); return false; }
        if (!getWorld().isClient && getState() == DEFEATED) return false;
        if (!getWorld().isClient && getState() == BREACHED && getHealth() - amount <= getMaxHealth() * 0.2f && hasCell) { recontain(); return false; }
        if (getState() == CONTAINED || getState() == ARRIVING) return source.isOf(net.minecraft.entity.damage.DamageTypes.GENERIC_KILL) && super.damage(source, amount);
        return super.damage(source, amount);
    }

    // ---------- реакции на игроков ----------
    private void say(ServerPlayerEntity p, String msg) { p.sendMessage(Text.literal(msg), true); }
    private void snd(SoundEvent s, float pitch) { getWorld().playSound(null, getBlockPos(), s, SoundCategory.HOSTILE, 1.0f, pitch); }

    private void react(ServerPlayerEntity p) {
        double dist = p.distanceTo(this);
        int st = getState();
        if (st == ARRIVING) return;
        boolean caged = st == CONTAINED;
        switch (base()) {
            case S999 -> { if (dist < 7) { p.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 0, false, false)); ((ServerWorld) getWorld()).spawnParticles(ParticleTypes.HEART, getX(), getY() + 1.2, getZ(), 3, 0.3, 0.3, 0.3, 0.0); say(p, "§6SCP-999 радостно щекочет вас — вы чувствуете себя лучше."); reactCd = 100; } }
            case S131 -> { if (dist < 12) { say(p, "§eГлазастики внимательно следят за вами."); snd(SoundEvents.ENTITY_ENDERMAN_STARE, 1.6f); reactCd = 260; } }
            case S066 -> { if (dist < 12) { snd(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6f + random.nextFloat()); say(p, "§bСлышна мелодия: «Эрик…»"); reactCd = 120; } }
            case S1048 -> { if (dist < 8) { p.addStatusEffect(new StatusEffectInstance(StatusEffects.HASTE, 200, 0, false, false)); say(p, "§aМишка-строитель даёт вам кусочек вдохновения (Ускорение)."); reactCd = 300; } }
            case S049 -> { if (dist < 9) { say(p, "§8SCP-049: «Я чувствую в вас болезнь… позвольте помочь.»"); snd(SoundEvents.ENTITY_ZOMBIE_VILLAGER_AMBIENT, 0.6f); if (dist < 4) p.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 120, 0)); reactCd = 300; } }
            case S096 -> {
                Vec3d to = getEyePos().subtract(p.getEyePos());
                if (dist < 28 && p.getRotationVec(1f).dotProduct(to.normalize()) > 0.93 && p.canSee(this)) {
                    snd(SoundEvents.ENTITY_GHAST_SCREAM, 0.5f); say(p, "§4SCP-096 увидел, что вы смотрите на его лицо!"); reactCd = 160;
                    if (caged) { if (random.nextFloat() < 0.5f) breach(); } else if (st == WILD) { setState(BREACHED); }
                }
            }
            case S106 -> { if (dist < 7) { p.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 120, 0, false, false)); snd(SoundEvents.ENTITY_WARDEN_HEARTBEAT, 0.5f); say(p, "§2Стены вокруг будто гниют…"); reactCd = 200; } }
            case S682 -> { if (dist < 12) { snd(SoundEvents.ENTITY_RAVAGER_ROAR, 0.5f); say(p, "§cSCP-682 рычит и бьётся о стену!"); reactCd = 260; } }
            case S035 -> { if (dist < 9) { p.addStatusEffect(new StatusEffectInstance(StatusEffects.NAUSEA, 160, 0)); say(p, "§5«Сними… маску… подойди ближе…»"); reactCd = 240; } }
            case S457 -> { if (dist < 4 && !caged) p.setOnFireFor(2); if (dist < 10) { say(p, "§6Вам жарко рядом с SCP-457."); reactCd = 200; } }
            case S939 -> { if (dist < 12) { snd(SoundEvents.ENTITY_VILLAGER_AMBIENT, 0.7f); say(p, "§c«Помоги… я здесь…» — голос кажется знакомым."); reactCd = 260; } }
            case S173 -> { if (dist < 6 && isWatched() == false && !caged) say(p, "§4Не отводите взгляд от SCP-173!"); reactCd = 60; }
            default -> { }
        }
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
        if ((st == ARRIVING || st == WILD || st == ARENA) && age % 20 == 0) addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 40, 0, false, false));
        if (reactCd > 0) reactCd--;
        else if (age % 10 == 0) {
            PlayerEntity pl = getWorld().getClosestPlayer(this, 16);
            if (pl instanceof ServerPlayerEntity sp && !sp.isSpectator()) react(sp);
        }
        if (st == CONTAINED && hasCell) {
            if (age % 20 == 0 && squaredDistanceTo(cx, cy, cz) > 9) refreshPositionAndAngles(cx, cy, cz, getYaw(), 0);
            if (base().needsWatch) {
                if (!watchedCache) { if (++unwatchedTicks > 200) { unwatchedTicks = 0; breach(); } } else unwatchedTicks = 0;
            }
        }
        if (st == BREACHED && hasCell && age % 200 == 0 && squaredDistanceTo(cx, cy, cz) > 120 * 120) recontain();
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
        n.putInt("code", code); n.putInt("cellIdx", cellIndex); n.putBoolean("hasCell", hasCell); n.putDouble("cx", cx); n.putDouble("cy", cy); n.putDouble("cz", cz);
        n.putBoolean("hasCam", hasCamera); n.putInt("camx", camera.getX()); n.putInt("camy", camera.getY()); n.putInt("camz", camera.getZ());
        n.putBoolean("hasLift", hasLift); n.putDouble("ltx", ltx); n.putDouble("lty", lty); n.putDouble("ltz", ltz); n.putDouble("lbx", lbx); n.putDouble("lby", lby); n.putDouble("lbz", lbz);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound n) {
        super.readCustomDataFromNbt(n);
        dataTracker.set(KIND, n.getInt("kind")); dataTracker.set(STATE, n.getInt("state"));
        dataTracker.set(SCALE, n.getInt("scale") == 0 ? 100 : n.getInt("scale")); dataTracker.set(CLS, n.getInt("cls"));
        code = n.getInt("code"); cellIndex = n.contains("cellIdx") ? n.getInt("cellIdx") : -1;
        hasCell = n.getBoolean("hasCell"); cx = n.getDouble("cx"); cy = n.getDouble("cy"); cz = n.getDouble("cz");
        hasCamera = n.getBoolean("hasCam"); camera = new BlockPos(n.getInt("camx"), n.getInt("camy"), n.getInt("camz"));
        hasLift = n.getBoolean("hasLift"); ltx = n.getDouble("ltx"); lty = n.getDouble("lty"); ltz = n.getDouble("ltz"); lbx = n.getDouble("lbx"); lby = n.getDouble("lby"); lbz = n.getDouble("lbz");
        if (hasCustomName()) setCustomNameVisible(true);
    }
}
