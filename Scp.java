package dev.scp.tycoon;

/** Каталог аномалий. Код 0..11 — встроенные, 100+ — созданные игроком в Лаборатории. */
public enum Scp {
    S173("scp173", "SCP-173 Скульптура", 1, 1.0f, 80, 20, 0.55f, 2, 220_000, true),
    S049("scp049", "SCP-049 Чумной доктор", 1, 1.1f, 90, 10, 0.28f, 3, 260_000, false),
    S096("scp096", "SCP-096 Скромник", 1, 1.35f, 120, 14, 0.50f, 4, 380_000, false),
    S106("scp106", "SCP-106 Старик", 2, 1.0f, 150, 16, 0.30f, 6, 900_000, false),
    S682("scp682", "SCP-682 Неуязвимая рептилия", 2, 1.9f, 300, 22, 0.30f, 8, 2_200_000, false),
    S999("scp999", "SCP-999 Щекотун", 0, 0.6f, 30, 0, 0.25f, 1, 60_000, false),
    S131("scp131", "SCP-131 Глазастики", 0, 0.5f, 20, 0, 0.30f, 1, 70_000, false),
    S035("scp035", "SCP-035 Маска", 1, 1.0f, 70, 9, 0.30f, 3, 240_000, false),
    S457("scp457", "SCP-457 Горящий человек", 2, 1.0f, 110, 12, 0.30f, 5, 750_000, false),
    S939("scp939", "SCP-939 Многоголосый", 2, 1.25f, 160, 18, 0.45f, 7, 1_300_000, false),
    S1048("scp1048", "SCP-1048 Мишка-строитель", 0, 0.55f, 25, 0, 0.25f, 2, 90_000, false),
    S066("scp066", "SCP-066 Эрик", 0, 0.7f, 30, 0, 0.25f, 2, 80_000, false);

    public final String key, title;
    public final int cls, tier, dmg, hp;
    public final float scale, speed;
    public final long cost;
    public final boolean needsWatch;

    Scp(String key, String title, int cls, float scale, int hp, int dmg, float speed, int tier, long cost, boolean needsWatch) {
        this.key = key; this.title = title; this.cls = cls; this.scale = scale; this.hp = hp; this.dmg = dmg;
        this.speed = speed; this.tier = tier; this.cost = cost; this.needsWatch = needsWatch;
    }

    public static final int CUSTOM_BASE = 100;
    public static final String[] CLS_NAMES = {"Safe", "Euclid", "Keter"};

    public static Scp base(int code) {
        return values()[Math.floorMod(code, values().length)];
    }

    public static Scp byKey(String k) {
        for (Scp s : values()) if (s.key.equalsIgnoreCase(k)) return s;
        return null;
    }
}
