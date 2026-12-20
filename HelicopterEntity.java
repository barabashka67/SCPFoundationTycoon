package dev.scp.tycoon.entity;

import dev.scp.tycoon.WorldOps;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import java.util.UUID;

/** Вертолёт доставки Класса-D: прилетает, садится, высаживает заключённых, улетает. */
public class HelicopterEntity extends Entity {
    private int state, timer, count;
    private BlockPos pad = BlockPos.ORIGIN;
    private UUID owner;
    private boolean ready;

    public HelicopterEntity(EntityType<?> type, World world) {
        super(type, world);
        this.noClip = true;
        this.setNoGravity(true);
    }

    public void setup(BlockPos pad, int count, UUID owner) {
        this.pad = pad; this.count = count; this.owner = owner; this.ready = true;
    }

    @Override protected void initDataTracker() { }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient || !ready || !(getWorld() instanceof ServerWorld sw)) return;
        double tx = pad.getX() + 0.5, tz = pad.getZ() + 0.5;
        switch (state) {
            case 0 -> { // подлёт
                double dx = tx - getX(), dz = tz - getZ(), dist = Math.sqrt(dx * dx + dz * dz);
                if (dist < 1.5) { state = 1; break; }
                double sp = Math.min(1.1, dist);
                setYaw((float) (MathHelper.atan2(dz, dx) * 57.29578) - 90f);
                setPosition(getX() + dx / dist * sp, getY(), getZ() + dz / dist * sp);
            }
            case 1 -> { // посадка
                double y = pad.getY() + 1.2;
                if (getY() <= y + 0.05) { state = 2; timer = 0; break; }
                setPosition(tx, Math.max(y, getY() - 0.3), tz);
            }
            case 2 -> { // высадка
                timer++;
                if (timer == 30) WorldOps.unloadDClass(sw, pad, count, owner);
                if (timer > 90) state = 3;
            }
            default -> { // вылет
                setPosition(getX() + Math.sin(-getYaw() * 0.01745) * 0.5, getY() + 0.45, getZ() + Math.cos(-getYaw() * 0.01745) * 0.5);
                if (getY() > pad.getY() + 70) discard();
            }
        }
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound n) { discard(); } // вертолёты не сохраняются между сессиями

    @Override protected void writeCustomDataToNbt(NbtCompound n) { }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() { return new EntitySpawnS2CPacket(this); }

    @Override public boolean isCollidable() { return false; }
    @Override public boolean canHit() { return false; }
}
