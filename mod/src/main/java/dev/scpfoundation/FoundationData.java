package dev.scpfoundation;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.PersistentState;
import net.minecraft.datafixer.DataFixTypes;

public final class FoundationData extends PersistentState {
    private static final Type<FoundationData> TYPE =
        new Type<>(FoundationData::new, FoundationData::fromNbt, DataFixTypes.LEVEL);

    private int credits = 2500;
    private int power = 100;
    private int researchers;
    private int guards;
    private int engineers;
    private int medics;
    private int dClass;
    private int research = 0;
    private int completedOperations = 0;
    private int alertLevel = 0;
    private boolean lockdown = false;
    private boolean starterBuilt = false;
    private int buildingIndex = 0;

    public static FoundationData get(net.minecraft.server.world.ServerWorld world) {
        return world.getPersistentStateManager().getOrCreate(TYPE, "scp_foundation_data");
    }

    private static FoundationData fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        FoundationData d = new FoundationData();
        d.credits = nbt.getInt("credits");
        d.power = nbt.getInt("power");
        d.researchers = nbt.getInt("researchers");
        d.guards = nbt.getInt("guards");
        d.engineers = nbt.getInt("engineers");
        d.medics = nbt.getInt("medics");
        d.dClass = nbt.getInt("dClass");
        d.research = nbt.getInt("research");
        d.completedOperations = nbt.getInt("completedOperations");
        d.alertLevel = nbt.getInt("alertLevel");
        d.lockdown = nbt.getBoolean("lockdown");
        d.starterBuilt = nbt.getBoolean("starterBuilt");
        d.buildingIndex = nbt.getInt("buildingIndex");
        return d;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        nbt.putInt("credits", credits);
        nbt.putInt("power", power);
        nbt.putInt("researchers", researchers);
        nbt.putInt("guards", guards);
        nbt.putInt("engineers", engineers);
        nbt.putInt("medics", medics);
        nbt.putInt("dClass", dClass);
        nbt.putInt("research", research);
        nbt.putInt("completedOperations", completedOperations);
        nbt.putInt("alertLevel", alertLevel);
        nbt.putBoolean("lockdown", lockdown);
        nbt.putBoolean("starterBuilt", starterBuilt);
        nbt.putInt("buildingIndex", buildingIndex);
        return nbt;
    }

    public int credits() { return credits; }
    public int power() { return power; }
    public int researchers() { return researchers; }
    public int guards() { return guards; }
    public int engineers() { return engineers; }
    public int medics() { return medics; }
    public int dClass() { return dClass; }
    public int research() { return research; }
    public int completedOperations() { return completedOperations; }
    public int alertLevel() { return alertLevel; }
    public boolean lockdown() { return lockdown; }
    public boolean starterBuilt() { return starterBuilt; }
    public int allocateBuildingIndex() { int index = buildingIndex++; markDirty(); return index; }

    public boolean spend(int amount) {
        if (amount < 0 || credits < amount) return false;
        credits -= amount; markDirty(); return true;
    }
    public void earn(int amount) { credits += amount; markDirty(); }
    public void addResearch(int amount) { research += amount; markDirty(); }
    public void operationCompleted() { completedOperations++; earn(350); }
    public void setAlertLevel(int value) { alertLevel = Math.max(0, Math.min(3, value)); markDirty(); }
    public void toggleLockdown() { lockdown = !lockdown; markDirty(); }
    public void setStarterBuilt() { starterBuilt = true; markDirty(); }
    public void hire(String role) {
        switch (role) {
            case "researcher" -> researchers++;
            case "guard" -> guards++;
            case "engineer" -> engineers++;
            case "medic" -> medics++;
            case "dclass" -> dClass++;
        }
        markDirty();
    }
}
