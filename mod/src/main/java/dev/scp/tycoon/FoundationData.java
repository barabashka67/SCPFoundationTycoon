package dev.scp.tycoon;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** Всё состояние Фонда одного игрока + вся игровая логика (экономика, эксперименты, прорывы). */
public class FoundationData {
    public static final int CYCLE_TICKS = 12000; // 1 игровой день = 10 минут

    public long money = 75_000, lastIncome = 0, lastUpkeep = 0;
    public int staff = 0, dclass = 0, mtf = 0, security = 50, research = 0, level = 1, favor = 50;
    public int safe = 0, euclid = 0, keter = 0, day = 1, o5Cooldown = 0;
    public int experiments = 0, breaches = 0, dclassDead = 0;
    public boolean welcomed = false;
    public boolean facilityBuilt = false, starterNpcsSpawned = false;
    public boolean starterDDelivered = false, starterSectorBuilt = false, starterWorkersHired = false, starterCameraInstalled = false;
    public int facilityX = 0, facilityY = 0, facilityZ = 0;
    public int facilityStyle = 0, eastWing = 0, staffWing = 0, extraChambers = 0, powerLevel = 1;
    public final List<String> log = new ArrayList<>();
    public final List<String> scpArchive = new ArrayList<>();
    public int customScpCount = 0;
    private static final String[] DISCOVERY_POOL = {
        "SCP-005 — Главный ключ [Safe]", "SCP-008 — Чума зомби [Euclid]", "SCP-012 — Плохая композиция [Euclid]", "SCP-035 — Одержимая маска [Keter]",
        "SCP-049 — Чумной доктор [Euclid]", "SCP-055 — Неизвестный объект [Keter]", "SCP-066 — Эрик [Euclid]", "SCP-073 — Каин [Safe]",
        "SCP-076 — Авель [Keter]", "SCP-079 — Старый ИИ [Euclid]", "SCP-087 — Лестница [Euclid]", "SCP-096 — Застенчивый парень [Euclid]",
        "SCP-106 — Старик [Keter]", "SCP-131 — Глазастики [Safe]", "SCP-173 — Скульптура [Euclid]", "SCP-1981 — Рональд Рейган [Euclid]",
        "SCP-207 — Бутылки колы [Safe]", "SCP-294 — Кофейный автомат [Safe]", "SCP-303 — Дверной демон [Euclid]", "SCP-372 — Периферийный прыгун [Euclid]",
        "SCP-457 — Горящий человек [Keter]", "SCP-500 — Панацея [Safe]", "SCP-513 — Колокольчик [Euclid]", "SCP-682 — Неуничтожимая рептилия [Keter]",
        "SCP-714 — Нефритовое кольцо [Safe]", "SCP-914 — Заводной механизм [Safe]", "SCP-939 — С множеством голосов [Keter]", "SCP-999 — Щупальце радости [Safe]",
        "SCP-1000 — Бигфут [Keter]", "SCP-1048 — Строитель медведей [Keter]", "SCP-1123 — Череп [Safe]", "SCP-1499 — Советский противогаз [Euclid]",
        "SCP-2000 — Deus Ex Machina [Thaumiel]", "SCP-3008 — ИКЕА [Euclid]"
    };
    private static final String[] CUSTOM_NAMES = {"Безмолвный наблюдатель","Стеклянный узел","Пустой коридор","Красный архив","Слепой механизм","Эхо под землёй","Нулевой посетитель","Зеркальная тень"};

    private static final String[] SAFE_N = {"SCP-914", "SCP-500", "SCP-1025", "SCP-131", "SCP-999"};
    private static final String[] EUCLID_N = {"SCP-173", "SCP-049", "SCP-096", "SCP-079", "SCP-012"};
    private static final String[] KETER_N = {"SCP-106", "SCP-682", "SCP-3125", "SCP-2000", "SCP-610"};

    // ---------- лимиты и экономика ----------
    public int capacity() { return 2 + level * 2; }
    public int maxStaff() { return 8 + 8 * level; }
    public int maxDClass() { return 8 + 10 * level; }
    public int maxMtf() { return 1 + level; }
    public int anomalies() { return safe + euclid + keter; }
    public long securityCost() { return 120_000L + security * 3_500L; }
    public int levelCost() { return 60 * level * level; }
    public boolean spend(long cost) { return pay(cost); }

    public long income() {
        long base = safe * 1_500L + euclid * 4_500L + keter * 12_000L;
        double scale = 1.0 + 0.15 * (level - 1) + staff * 0.004;
        return (long) (base * scale) + 2_500;
    }
    public long upkeep() {
        return staff * 1_200L + dclass * 180L + mtf * 4_000L + anomalies() * 1_500L;
    }

    public static String fmt(long v) { return String.format(Locale.US, "$%,d", v); }

    public void log(String s) {
        log.add("[День " + day + "] " + s);
        while (log.size() > 40) log.remove(0);
    }

    private boolean pay(long c) {
        if (money < c) { log("Недостаточно средств: нужно " + fmt(c)); return false; }
        money -= c;
        return true;
    }

    // ---------- действия из меню ----------
    public void act(int a) {
        switch (a) {
            case 0 -> hireDClass(1);
            case 1 -> hireDClass(10);
            case 2 -> hireStaff();
            case 3 -> hireMtf();
            case 4 -> upgradeSecurity();
            case 5 -> buyAnomaly(0);
            case 6 -> buyAnomaly(1);
            case 7 -> buyAnomaly(2);
            case 8 -> experiment();
            case 9 -> upgradeLevel();
            case 10 -> requestO5();
            case 11 -> fieldExpedition();
            case 12 -> createCustomScp();
            default -> { }
        }
    }

    private void hireDClass(int n) {
        if (dclass + n > maxDClass()) { log("Блок Класса-D переполнен (макс. " + maxDClass() + ")."); return; }
        if (!pay(8_000L * n)) return;
        dclass += n;
        log("Переведено заключённых в Класс-D: " + n);
    }

    private void hireStaff() {
        if (staff >= maxStaff()) { log("Штат заполнен (макс. " + maxStaff() + "). Повысьте уровень Фонда."); return; }
        if (!pay(35_000)) return;
        staff++;
        log("Нанят новый сотрудник. Штат: " + staff);
    }

    private void hireMtf() {
        if (mtf >= maxMtf()) { log("Достигнут лимит отрядов МОГ (" + maxMtf() + ")."); return; }
        if (!pay(400_000)) return;
        mtf++;
        log("Развёрнут отряд МОГ. Всего отрядов: " + mtf);
    }

    private void upgradeSecurity() {
        if (security >= 100) { log("Безопасность уже максимальна."); return; }
        if (!pay(securityCost())) return;
        security = Math.min(100, security + 5);
        log("Системы охраны усилены. Безопасность: " + security + "%");
    }

    private void buyAnomaly(int cls) {
        String[] names = cls == 0 ? SAFE_N : cls == 1 ? EUCLID_N : KETER_N;
        String cn = cls == 0 ? "Безопасный" : cls == 1 ? "Евклид" : "Кетер";
        long cost = cls == 0 ? 90_000 : cls == 1 ? 350_000 : 1_500_000;
        int need = cls + 1;
        if (level < need) { log("Класс «" + cn + "» требует уровень Фонда " + need + "."); return; }
        if (anomalies() >= capacity()) { log("Нет свободных камер (" + capacity() + "). Повысьте уровень Фонда."); return; }
        if (!pay(cost)) return;
        if (cls == 0) safe++; else if (cls == 1) euclid++; else keter++;
        log("Аномалия помещена в содержание: " + names[ThreadLocalRandom.current().nextInt(names.length)] + " (" + cn + ")");
    }

    private void experiment() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        if (anomalies() == 0) { log("Нет аномалий для экспериментов."); return; }
        if (dclass < 1) { log("Нет Класса-D для экспериментов."); return; }
        int roll = r.nextInt(anomalies());
        int cls = roll < safe ? 0 : roll < safe + euclid ? 1 : 2;
        String[] names = cls == 0 ? SAFE_N : cls == 1 ? EUCLID_N : KETER_N;
        String n = names[r.nextInt(names.length)];
        double mort = new double[]{0.25, 0.50, 0.80}[cls] - level * 0.03 - security * 0.0015;
        mort = Math.max(0.05, mort);
        int rp = (int) ((new int[]{4, 10, 25}[cls] + r.nextInt(5)) * (1 + staff * 0.01));
        long gain = new long[]{8_000, 25_000, 70_000}[cls];
        experiments++;
        research += rp;
        money += gain;
        favor = Math.min(100, favor + 1);
        if (r.nextDouble() < mort) {
            dclass--; dclassDead++;
            log("Эксперимент с " + n + ": Класс-D погиб. +" + rp + " ОИ, " + fmt(gain));
        } else {
            log("Эксперимент с " + n + ": субъект выжил. +" + rp + " ОИ, " + fmt(gain));
        }
        if (cls == 2 && staff > 0 && r.nextDouble() < 0.15) {
            staff--; favor = Math.max(0, favor - 2);
            log("ИНЦИДЕНТ: при опыте с Кетер-объектом погиб сотрудник.");
        }
    }

    private void upgradeLevel() {
        if (level >= 10) { log("Достигнут максимальный уровень Фонда."); return; }
        if (research < levelCost()) { log("Нужно " + levelCost() + " очков исследований."); return; }
        long expansionCost = 150_000L * level * level;
        if (!pay(expansionCost)) return;
        research -= levelCost();
        level++;
        log("Фонд расширен до уровня " + level + "! Новые камеры и лимиты персонала.");
    }

    private void requestO5() {
        if (o5Cooldown > 0) { log("Совет О5 не принимает запросы ещё " + o5Cooldown + " дн."); return; }
        if (favor < 20) { favor = Math.max(0, favor - 2); log("Совет О5 отклонил запрос: вы утратили доверие."); return; }
        long grant = favor * 4_000L * level;
        money += grant;
        favor -= 10;
        o5Cooldown = 6;
        log("Совет О5 выделил финансирование: " + fmt(grant));
    }

    private void fieldExpedition() {
        if (!pay(125_000)) return;
        List<String> available = new ArrayList<>();
        for (String entry : DISCOVERY_POOL) if (!scpArchive.contains(entry)) available.add(entry);
        if (available.isEmpty()) { money += 25_000; log("Все объекты каталога уже обнаружены."); return; }
        String found = available.get(ThreadLocalRandom.current().nextInt(available.size()));
        scpArchive.add(found);
        if (found.contains("[Safe]") || found.contains("[Thaumiel]")) safe++; else if (found.contains("[Keter]")) keter++; else euclid++;
        research += 8;
        log("ПОЛЕВАЯ ГРУППА ОБНАРУЖИЛА: " + found + ". Объект внесён в архив; подготовьте камеру содержания.");
    }

    private void createCustomScp() {
        if (research < 150) { log("Для создания собственного SCP нужно 150 ОИ."); return; }
        if (!pay(300_000)) return;
        research -= 150; customScpCount++;
        String name = CUSTOM_NAMES[ThreadLocalRandom.current().nextInt(CUSTOM_NAMES.length)];
        String cls = new String[]{"Safe","Euclid","Keter"}[ThreadLocalRandom.current().nextInt(3)];
        String entry = String.format(Locale.ROOT, "SCP-C%03d — %s [Кастомный / %s]", customScpCount, name, cls);
        scpArchive.add(entry);
        if (cls.equals("Safe")) safe++; else if (cls.equals("Euclid")) euclid++; else keter++;
        log("СОЗДАН СОБСТВЕННЫЙ ОБЪЕКТ: " + entry + ". Изучите свойства и постройте камеру.");
    }

    // ---------- цикл (каждый «день») ----------
    public void runCycle() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        day++;
        lastIncome = income();
        lastUpkeep = upkeep();
        money += lastIncome - lastUpkeep;
        if (money < 0) {
            money = 0;
            security = Math.max(0, security - 5);
            favor = Math.max(0, favor - 3);
            log("Бюджет исчерпан! Зарплаты задержаны, безопасность падает.");
        }
        if (o5Cooldown > 0) o5Cooldown--;

        double threat = safe + euclid * 3.0 + keter * 8.0;
        double chance = threat * 0.012 * (1 - security / 100.0 * 0.9) * (1 - Math.min(mtf, 10) * 0.05);
        chance = Math.min(0.5, chance);
        if (r.nextDouble() < chance) {
            breaches++;
            int lostStaff = Math.min(staff, 1 + r.nextInt(1 + (int) (threat / 6)));
            int lostD = Math.min(dclass, r.nextInt(1 + (int) (threat / 2)));
            if (mtf > 0) { lostStaff /= 2; lostD /= 2; }
            staff -= lostStaff; dclass -= lostD; dclassDead += lostD;
            long fine = 15_000L * (1 + (int) (threat / 5));
            money = Math.max(0, money - fine);
            favor = Math.max(0, favor - 5);
            log("ПРОРЫВ СОДЕРЖАНИЯ! Потери: сотрудники " + lostStaff + ", Класс-D " + lostD + ", ущерб " + fmt(fine));
        }
        favor = Math.max(0, Math.min(100, favor));
    }

    // ---------- NBT ----------
    public NbtCompound toNbt() {
        NbtCompound n = new NbtCompound();
        n.putLong("money", money); n.putLong("lastIncome", lastIncome); n.putLong("lastUpkeep", lastUpkeep);
        n.putInt("staff", staff); n.putInt("dclass", dclass); n.putInt("mtf", mtf);
        n.putInt("security", security); n.putInt("research", research); n.putInt("level", level);
        n.putInt("favor", favor); n.putInt("safe", safe); n.putInt("euclid", euclid); n.putInt("keter", keter);
        n.putInt("day", day); n.putInt("o5Cooldown", o5Cooldown); n.putInt("experiments", experiments);
        n.putInt("breaches", breaches); n.putInt("dclassDead", dclassDead); n.putBoolean("welcomed", welcomed);
        NbtList l = new NbtList();
        for (String s : log) l.add(NbtString.of(s));
        n.put("log", l);
        NbtList archive = new NbtList();
        for (String s : scpArchive) archive.add(NbtString.of(s));
        n.put("scpArchive", archive);
        n.putInt("customScpCount", customScpCount);
        n.putBoolean("facilityBuilt", facilityBuilt); n.putBoolean("starterNpcsSpawned", starterNpcsSpawned);
        n.putBoolean("starterDDelivered", starterDDelivered); n.putBoolean("starterSectorBuilt", starterSectorBuilt);
        n.putBoolean("starterWorkersHired", starterWorkersHired); n.putBoolean("starterCameraInstalled", starterCameraInstalled);
        n.putInt("facilityX", facilityX); n.putInt("facilityY", facilityY); n.putInt("facilityZ", facilityZ);
        n.putInt("facilityStyle", facilityStyle); n.putInt("eastWing", eastWing); n.putInt("staffWing", staffWing);
        n.putInt("extraChambers", extraChambers); n.putInt("powerLevel", powerLevel);
        return n;
    }

    public static FoundationData fromNbt(NbtCompound n) {
        FoundationData d = new FoundationData();
        d.money = n.getLong("money"); d.lastIncome = n.getLong("lastIncome"); d.lastUpkeep = n.getLong("lastUpkeep");
        d.staff = n.getInt("staff"); d.dclass = n.getInt("dclass"); d.mtf = n.getInt("mtf");
        d.security = n.getInt("security"); d.research = n.getInt("research"); d.level = Math.max(1, n.getInt("level"));
        d.favor = n.getInt("favor"); d.safe = n.getInt("safe"); d.euclid = n.getInt("euclid"); d.keter = n.getInt("keter");
        d.day = Math.max(1, n.getInt("day")); d.o5Cooldown = n.getInt("o5Cooldown"); d.experiments = n.getInt("experiments");
        d.breaches = n.getInt("breaches"); d.dclassDead = n.getInt("dclassDead"); d.welcomed = n.getBoolean("welcomed");
        NbtList l = n.getList("log", NbtElement.STRING_TYPE);
        for (int i = 0; i < l.size(); i++) d.log.add(l.getString(i));
        NbtList archive = n.getList("scpArchive", NbtElement.STRING_TYPE);
        for (int i = 0; i < archive.size(); i++) d.scpArchive.add(archive.getString(i));
        d.customScpCount = n.getInt("customScpCount");
        d.facilityBuilt = n.getBoolean("facilityBuilt"); d.starterNpcsSpawned = n.getBoolean("starterNpcsSpawned");
        d.starterDDelivered = n.getBoolean("starterDDelivered"); d.starterSectorBuilt = n.getBoolean("starterSectorBuilt");
        d.starterWorkersHired = n.getBoolean("starterWorkersHired"); d.starterCameraInstalled = n.getBoolean("starterCameraInstalled");
        d.facilityX = n.getInt("facilityX"); d.facilityY = n.getInt("facilityY"); d.facilityZ = n.getInt("facilityZ");
        d.facilityStyle = n.getInt("facilityStyle"); d.eastWing = n.getInt("eastWing"); d.staffWing = n.getInt("staffWing");
        d.extraChambers = n.getInt("extraChambers"); d.powerLevel = Math.max(1, n.getInt("powerLevel"));
        return d;
    }
}
