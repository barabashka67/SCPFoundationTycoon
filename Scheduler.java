package dev.scp.tycoon;

import java.util.ArrayList;
import java.util.List;

/** Отложенные задачи (стройка, шлюзы, события) — тикается из серверного тика. */
public final class Scheduler {
    private static final class Task { int t; final Runnable r; Task(int t, Runnable r) { this.t = t; this.r = r; } }
    private static final List<Task> TASKS = new ArrayList<>();
    private Scheduler() { }

    public static void after(int ticks, Runnable r) { TASKS.add(new Task(ticks, r)); }

    public static void tick() {
        if (TASKS.isEmpty()) return;
        for (Task t : new ArrayList<>(TASKS)) {
            if (--t.t <= 0) { TASKS.remove(t); try { t.r.run(); } catch (Exception e) { e.printStackTrace(); } }
        }
    }

    public static void clear() { TASKS.clear(); }
}
