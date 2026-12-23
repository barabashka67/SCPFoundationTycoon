package dev.scp.tycoon;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Сохраняет Фонд каждого игрока вместе с миром. */
public class FoundationState extends PersistentState {
    private final Map<UUID, FoundationData> map = new HashMap<>();

    public static FoundationState get(MinecraftServer server) {
        PersistentStateManager m = server.getOverworld().getPersistentStateManager();
        return m.getOrCreate(FoundationState::fromNbt, FoundationState::new, "scptycoon_foundation");
    }

    public Map<UUID, FoundationData> all() { return map; }

    public FoundationData of(UUID id) { return map.computeIfAbsent(id, k -> new FoundationData()); }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        NbtCompound all = new NbtCompound();
        map.forEach((k, v) -> all.put(k.toString(), v.toNbt()));
        nbt.put("players", all);
        return nbt;
    }

    public static FoundationState fromNbt(NbtCompound nbt) {
        FoundationState s = new FoundationState();
        NbtCompound all = nbt.getCompound("players");
        for (String k : all.getKeys()) s.map.put(UUID.fromString(k), FoundationData.fromNbt(all.getCompound(k)));
        return s;
    }
}
