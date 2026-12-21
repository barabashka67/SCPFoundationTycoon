package dev.scp.tycoon;

import net.minecraft.nbt.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** Состояние Фонда одного игрока + экономика и правила. Мировые эффекты уходят в очередь pending. */
public class FoundationData {
    public static final int CYCLE_TICKS = 400;
    public static final int MAX_CELLS = 18;
    public static final int MAX_LEVEL = 10;

    // операции для мира (не сохраняются): {тип, a, b}
    public static final int OP_HELI = 1, OP_BUILD = 2, OP_SCP = 3, OP_NPC = 4, OP_REMOVE_NPC = 5, OP_BREACH = 6, OP_REBUILD = 7, OP_ITEM = 8, OP_EXPERIMENT = 9, OP_CELL_DOOR = 10;
    public final transient List<int[]> pending = new ArrayList<>();

    public long money = 250_000, lastIncome, lastUpkeep;
    public int scientists, engineers, dclass, mtf, security = 40, research, level = 1, favor = 50;
    public int day = 1, o5Cooldown, experiments, breaches, dclassDead;
    // 0 нет события; 1 беспорядки; 2 бунт; 3 побег; 4 забастовка; 5 саботаж.
    public int dclassEvent, dclassEventTicks, dclassEventCooldown;
    public int powerLevel = 1, alarmTicks, incident, mtfCooldown;
    public boolean lockdown, powerFailure;
    public boolean welcomed, baseBuilt;
    public int starter;            // бит = бесплатный стартовый шаг уже использован
    public int sectors;            // битовая маска завершённых секторов
    public int constructionSector = -1, constructionTicks;
    public boolean constructionStarted;
    public int style, wallLevel;
    public int baseX, baseY, baseZ;
    public int[] cells = new int[MAX_CELLS]; // 0 = пусто, иначе код SCP + 1
    public boolean[] cellOpen = new boolean[MAX_CELLS]; // состояние двух створок гермошлюза
    public final List<String> customName = new ArrayList<>();
    public final List<int[]> custom = new ArrayList<>(); // {базовая модель, класс, размер%}
    public final List<String> log = new ArrayList<>();

    // ---------- производные величины ----------
    public int staff() { return scientists + engineers; }
    public boolean has(int sector) { return (sectors & (1 << sector)) != 0; }
    public boolean isBuilding(int sector) { return constructionSector == sector; }
    public int constructionPercent() { return constructionSector < 0 ? 0 : Math.min(100, constructionTicks * 100 / 1200); }
    public int contSectors() { return (has(2) ? 1 : 0) + (has(3) ? 1 : 0) + (has(4) ? 1 : 0); }
    public int cellSlots() { return contSectors() * 6; }
    public int anomalies() { int n = 0; for (int c : cells) if (c != 0) n++; return n; }
    public int capacity() { return Math.min(cellSlots(), 3 + 2 * level); }
    public int maxStaff() { return 6 + 6 * level; }
    public int maxDClass() { return has(0) ? 20 + 10 * level : 0; }
    public int maxMtf() { return has(6) ? 2 + level : 0; }
    public int guards() { return Math.min(14, 2 + (has(5) ? 4 : 0) + security / 20); }
    public long levelCost() { return 100L * level * level * level; }
    public long securityCost() { return 40_000L + security * 2_000L; }
    public long powerCost() { return 55_000L * powerLevel; }
    public int effectiveSecurity() { return Math.max(0, Math.min(100, security + (powerFailure ? -20 : powerLevel * 3) + (lockdown ? 15 : 0))); }

    public int clsOf(int code) {
        if (code >= Scp.CUSTOM_BASE) { int i = code - Scp.CUSTOM_BASE; return i < custom.size() ? custom.get(i)[1] : 0; }
        return Scp.base(code).cls;
    }
    public String nameOf(int code) {
        if (code >= Scp.CUSTOM_BASE) { int i = code - Scp.CUSTOM_BASE; return i < customName.size() ? customName.get(i) : "Неизвестный объект"; }
        return Scp.base(code).title;
    }
    public int countCls(int cls) { int n = 0; for (int c : cells) if (c != 0 && clsOf(c - 1) == cls) n++; return n; }
    public int catalogSize() { return Scp.values().length + custom.size(); }
    public int codeAt(int i) { return i < Scp.values().length ? i : Scp.CUSTOM_BASE + (i - Scp.values().length); }
    public int tierOf(int code) { return code >= Scp.CUSTOM_BASE ? clsOf(code) * 3 + 1 : Scp.base(code).tier; }
    public long costOf(int code) { return code >= Scp.CUSTOM_BASE ? new long[]{100_000, 350_000, 1_100_000}[clsOf(code)] : Scp.base(code).cost; }

    public long income() {
        long base = countCls(0) * 3_000L + countCls(1) * 9_000L + countCls(2) * 25_000L;
        double scale = (1 + 0.12 * (level - 1)) * (1 + staff() * 0.01) * (has(7) ? 1.15 : 1.0);
        return (long) (base * scale) + 2_000;
    }
    public long upkeep() {
        int secs = Integer.bitCount(sectors);
        return scientists * 400L + engineers * 350L + dclass * 50L + mtf * 1_200L + anomalies() * 600L + secs * 500L + guards() * 300L + powerLevel * 900L + (lockdown ? 2_500L : 0L);
    }
    public static String fmt(long v) { return String.format(Locale.US, "$%,d", v); }

    public void log(String s) { log.add("[День " + day + "] " + s); while (log.size() > 40) log.remove(0); }
    private boolean pay(long c) { if (money < c) { log("Недостаточно средств: нужно " + fmt(c)); return false; } money -= c; return true; }
    private boolean free(int bit) { if ((starter & (1 << bit)) == 0) { starter |= 1 << bit; return true; } return false; }

    // ---------- действия ----------
    public void act(int a, int arg) {
        switch (a) {
            case 0 -> orderDClass();
            case 1 -> hireStaff(arg);
            case 2 -> hireMtf();
            case 3 -> upgradeSecurity();
            case 4 -> buyScp(arg);
            case 5 -> experiment();
            case 6 -> upgradeLevel();
            case 7 -> requestO5();
            case 8 -> buildSector(arg);
            case 9 -> setStyle(arg);
            case 10 -> buyItem(0, 20_000);
            case 11 -> buyItem(1, 5_000);
            case 12 -> upgradeWalls();
            case 13 -> setLockdown();
            case 14 -> upgradePower();
            case 15 -> resolveIncident();
            case 16 -> launchMtfOperation();
            case 17 -> breachSelectedCell(arg);
            case 18 -> experimentCell(arg);
            case 19 -> toggleCellDoors(arg);
            case 20 -> respondToDClassEvent();
            default -> { }
        }
    }

    private void orderDClass() {
        if (!has(0)) { log("Сначала постройте Блок Класса-D."); return; }
        if (dclass + 6 > maxDClass()) { log("Блок Класса-D переполнен (макс. " + maxDClass() + ")."); return; }
        if (!free(0) && !pay(12_000)) return;
        dclass += 6; pending.add(new int[]{OP_HELI, 6, 0});
        log("Вертолёт с 6 заключёнными вылетел на базу.");
    }

    private void hireStaff(int role) {
        if (staff() >= maxStaff()) { log("Штат заполнен (макс. " + maxStaff() + "). Повысьте уровень Фонда."); return; }
        long cost = role == 4 ? 12_000 : 15_000;
        boolean fr = (starter & 8) == 0 && staff() < 2;
        if (!fr && !pay(cost)) return;
        if (fr) { if (staff() == 1) starter |= 8; }
        if (role == 4) engineers++; else scientists++;
        pending.add(new int[]{OP_NPC, role == 4 ? 4 : 0, 1});
        log((role == 4 ? "Нанят инженер. " : "Нанят учёный. ") + "Штат: " + staff());
    }

    private void hireMtf() {
        if (mtf >= maxMtf()) { log(has(6) ? "Лимит отрядов МОГ." : "Постройте Базу МОГ."); return; }
        if (!pay(100_000)) return;
        mtf++; pending.add(new int[]{OP_NPC, 3, 2});
        log("Отряд МОГ прибыл. Отрядов: " + mtf);
    }

    private void upgradeSecurity() {
        if (security >= 100) { log("Безопасность максимальна."); return; }
        if (!pay(securityCost())) return;
        security = Math.min(100, security + 5); log("Охрана усилена: " + security + "%");
    }

    private void buyItem(int id, long cost) {
        if (!pay(cost)) return;
        pending.add(new int[]{OP_ITEM, id, 1}); log(id == 0 ? "Маяк содержания куплен." : "Камера наблюдения куплена.");
    }

    private void buildSector(int idx) {
        if (idx < 0 || idx >= Structures.SECS.length) return;
        Structures.Sec s = Structures.SECS[idx];
        if (has(idx)) { log("«" + s.name + "» уже построен."); return; }
        if (constructionSector >= 0) { log("Сначала завершите текущее строительство: " + Structures.SECS[constructionSector].name + " (" + constructionPercent() + "%)."); return; }
        if (level < s.tier) { log("«" + s.name + "» требует уровень Фонда " + s.tier + "."); return; }
        boolean fr = (idx == 0 && free(1)) || (idx == 2 && free(2));
        if (!fr && !pay(s.cost)) return;
        constructionSector = idx; constructionTicks = 0;
        pending.add(new int[]{OP_BUILD, idx, 0});
        log("СТРОЙПЛОЩАДКА ОТКРЫТА: " + s.name + ". Прибыла бригада, территория ограждена. " + (fr ? "Стартовый проект без оплаты." : "Материалы закуплены."));
    }

    private void setStyle(int st) {
        if (st == style) return;
        if (!pay(40_000)) return;
        style = st; pending.add(new int[]{OP_REBUILD, 0, 0}); log("Оформление базы изменено.");
    }

    private void upgradeWalls() {
        if (wallLevel >= 3) { log("Стены уже максимальной высоты."); return; }
        if (!pay(80_000L * (wallLevel + 1))) return;
        wallLevel++; pending.add(new int[]{OP_REBUILD, 0, 0}); log("Периметр укреплён.");
    }

    private void setLockdown() {
        lockdown = !lockdown;
        alarmTicks = lockdown ? 1200 : 0;
        log(lockdown ? "ПРОТОКОЛ ИЗОЛЯЦИИ: шлюзы закрыты, персоналу приказано укрыться." : "Протокол изоляции снят. Сектора разблокированы.");
        pending.add(new int[]{OP_REBUILD, 0, 0});
    }

    private void upgradePower() {
        if (powerLevel >= 5) { log("Энергосистема уже на максимальном уровне."); return; }
        if (!pay(powerCost())) return;
        powerLevel++;
        powerFailure = false;
        log("Энергосистема улучшена до уровня " + powerLevel + ". Резерв питания увеличен.");
    }

    private void respondToDClassEvent() {
        if (dclassEvent == 0) { log("В блоке Класса-D нет активных происшествий."); return; }
        long cost = switch (dclassEvent) { case 1 -> 12_000; case 2 -> 45_000; case 3 -> 35_000; case 4 -> 18_000; default -> 30_000; };
        if (!pay(cost)) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double strength = effectiveSecurity() * 0.004 + guards() * 0.035 + mtf * 0.12 + engineers * 0.015;
        double chance = Math.min(0.96, 0.30 + strength);
        if (dclassEvent == 4) chance = 0.98; // переговоры и улучшение условий
        if (r.nextDouble() < chance) {
            int resolved = dclassEvent;
            dclassEvent = 0; dclassEventTicks = 0; dclassEventCooldown = 3;
            favor = Math.min(100, favor + 1);
            if (resolved == 2 || resolved == 3) lockdown = true;
            log("ИНЦИДЕНТ КЛАССА-D ЛИКВИДИРОВАН: " + dClassEventName(resolved) + ". Охрана восстановила контроль.");
        } else {
            dclassEventTicks = Math.max(1, dclassEventTicks - 1);
            security = Math.max(0, security - 3);
            log("ОПЕРАЦИЯ ПРОВАЛЕНА: " + dClassEventName(dclassEvent) + " продолжается. Нужны подкрепления или более высокий уровень безопасности.");
        }
    }

    public boolean dclassRiotActive() { return dclassEvent == 2; }
    public boolean dclassEscapeActive() { return dclassEvent == 3; }

    public static String dClassEventName(int event) {
        return switch (event) {
            case 1 -> "напряжённость и драки";
            case 2 -> "массовый бунт";
            case 3 -> "попытка массового побега";
            case 4 -> "забастовка заключённых";
            case 5 -> "саботаж блока Класса-D";
            default -> "неизвестное происшествие";
        };
    }

    private void resolveIncident() {
        if (incident == 0) { log("Активных аварий нет."); return; }
        if (incident == 1) {
            if (!pay(45_000L + powerLevel * 5_000L)) return;
            powerFailure = false; incident = 0; security = Math.min(100, security + 2);
            log("Энергосистема восстановлена. Резервное питание снова работает.");
        } else if (incident == 2) {
            if (!pay(30_000)) return;
            security = Math.min(100, security + 10); favor = Math.min(100, favor + 2); incident = 0;
            log("Расследование саботажа завершено. Система безопасности усилена.");
        }
    }

    private void launchMtfOperation() {
        if (mtf <= 0) { log("Нет мобильных оперативных групп. Сначала наймите отряд МОГ."); return; }
        if (mtfCooldown > 0) { log("МОГ ещё не готова к следующей операции: " + mtfCooldown + " дн."); return; }
        if (!pay(20_000)) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double success = Math.min(0.92, 0.48 + mtf * 0.10 + effectiveSecurity() * 0.002 + engineers * 0.015);
        mtfCooldown = 3;
        if (r.nextDouble() < success) {
            long reward = 35_000L + level * 12_000L + mtf * 8_000L;
            money += reward; research += 5 + mtf * 2; favor = Math.min(100, favor + 3);
            security = Math.min(100, security + 2);
            log("ОПЕРАЦИЯ МОГ УСПЕШНА: периметр очищен, найдено оборудование. Награда " + fmt(reward) + " и +" + (5 + mtf * 2) + " ОИ.");
        } else {
            favor = Math.max(0, favor - 4);
            if (r.nextDouble() < 0.25 && mtf > 0) mtf--;
            log("ОПЕРАЦИЯ МОГ ПРОВАЛЕНА: группа отступила с потерями. Доверие О5 снижено.");
        }
    }

    private void buyScp(int code) {
        if (tierOf(code) > level) { log("Нужен уровень Фонда " + tierOf(code) + "."); return; }
        if (cellSlots() == 0) { log("Нет сектора содержания. Постройте его."); return; }
        if (anomalies() >= capacity()) { log("Нет свободных камер (" + capacity() + "). Повысьте уровень или постройте сектор."); return; }
        int cell = -1;
        for (int i = 0; i < cellSlots(); i++) if (cells[i] == 0) { cell = i; break; }
        if (cell < 0) { log("Нет свободных камер."); return; }
        boolean fr = code == 5 && free(4);
        if (!fr && !pay(costOf(code))) return;
        cells[cell] = code + 1;
        pending.add(new int[]{OP_SCP, code, cell});
        log("Заказана доставка аномалии: " + nameOf(code) + (fr ? " (бесплатно)" : ""));
    }

    private void experiment() {
        if (anomalies() == 0) { log("Нет аномалий для экспериментов."); return; }
        int pick = ThreadLocalRandom.current().nextInt(anomalies());
        for (int i = 0; i < cells.length; i++) if (cells[i] != 0 && pick-- == 0) { experimentCell(i); return; }
    }

    private void experimentCell(int cell) {
        if (cell < 0 || cell >= cellSlots() || cells[cell] == 0) { log("В этой камере нет SCP."); return; }
        if (dclass < 1) { log("Нет Класса-D для экспериментов."); return; }
        if (cellOpen[cell]) { log("Сначала закройте гермошлюз камеры."); return; }
        int code = cells[cell] - 1;
        dclass--;
        pending.add(new int[]{OP_EXPERIMENT, code, cell});
        log("ПРОЦЕДУРА НАЗНАЧЕНА: врач, охрана и Класс-D направляются к камере " + nameOf(code) + ". Результат будет после завершения опыта.");
    }

    private void breachSelectedCell(int cell) {
        if (cell < 0 || cell >= cellSlots() || cells[cell] == 0) { log("В этой камере нет SCP."); return; }
        cellOpen[cell] = true;
        pending.add(new int[]{OP_CELL_DOOR, cell, 1});
        pending.add(new int[]{OP_BREACH, cell, 0});
        log("ВНИМАНИЕ: аварийный шлюз камеры " + (cell + 1) + " открыт, инициирован выпуск объекта.");
    }

    private void toggleCellDoors(int cell) {
        if (cell < 0 || cell >= cellSlots() || cells[cell] == 0) { log("В этой камере нет SCP."); return; }
        cellOpen[cell] = !cellOpen[cell];
        pending.add(new int[]{OP_CELL_DOOR, cell, cellOpen[cell] ? 1 : 0});
        log("Шлюз камеры " + (cell + 1) + (cellOpen[cell] ? " открыт." : " герметично закрыт."));
    }

    private void upgradeLevel() {
        if (level >= MAX_LEVEL) { log("Достигнут максимальный уровень Фонда."); return; }
        if (research < levelCost()) { log("Нужно " + levelCost() + " очков исследований."); return; }
        research -= levelCost(); level++; log("Фонд расширен до уровня " + level + "!");
    }

    private void requestO5() {
        if (o5Cooldown > 0) { log("Совет О5 не принимает запросы ещё " + o5Cooldown + " дн."); return; }
        if (favor < 20) { favor = Math.max(0, favor - 2); log("Совет О5 отклонил запрос."); return; }
        long grant = favor * 3_000L * level; money += grant; favor -= 12; o5Cooldown = 8;
        log("Совет О5 выделил финансирование: " + fmt(grant));
    }

    /** Создание собственной аномалии в Лаборатории. */
    public void createCustom(String name, int base, int cls, int scale) {
        name = name.trim();
        if (name.isEmpty()) { log("Введите название аномалии."); return; }
        if (name.length() > 24) name = name.substring(0, 24);
        if (custom.size() >= 12) { log("Лимит собственных аномалий (12)."); return; }
        if (research < 30) { log("Для разработки нужно 30 ОИ."); return; }
        if (!pay(150_000)) return;
        research -= 30;
        customName.add(name); custom.add(new int[]{Math.floorMod(base, Scp.values().length), Math.max(0, Math.min(2, cls)), Math.max(50, Math.min(220, scale))});
        log("Разработана аномалия «" + name + "». Она добавлена в каталог содержания.");
    }

    // ---------- цикл («день») ----------
    public void runCycle() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        day++;
        lastIncome = income(); lastUpkeep = upkeep();
        money += lastIncome - lastUpkeep;
        if (money < 0) { money = 0; security = Math.max(0, security - 5); favor = Math.max(0, favor - 3); log("Бюджет исчерпан! Безопасность падает."); }
        if (o5Cooldown > 0) o5Cooldown--;
        if (dclassEventCooldown > 0) dclassEventCooldown--;
        if (dclassEvent != 0) {
            if (--dclassEventTicks <= 0) {
                int ended = dclassEvent;
                switch (ended) {
                    case 1 -> { security = Math.max(0, security - 5); favor = Math.max(0, favor - 2); }
                    case 2 -> {
                        int lost = Math.min(dclass, 1 + r.nextInt(3));
                        dclass = Math.max(0, dclass - lost);
                        dclassDead += lost; security = Math.max(0, security - 12); favor = Math.max(0, favor - 6);
                    }
                    case 3 -> {
                        int escaped = Math.min(dclass, 1 + r.nextInt(4));
                        dclass = Math.max(0, dclass - escaped); security = Math.max(0, security - 8); favor = Math.max(0, favor - 5);
                    }
                    case 4 -> { money = Math.max(0, money - 20_000); favor = Math.max(0, favor - 3); }
                    case 5 -> { security = Math.max(0, security - 15); incident = incident == 0 ? 2 : incident; }
                    default -> { }
                }
                log("ПРОИСШЕСТВИЕ ЗАВЕРШЕНО БЕЗ УСПЕШНОГО РЕАГИРОВАНИЯ: " + dClassEventName(ended) + ". Последствия внесены в отчёт.");
                dclassEvent = 0; dclassEventTicks = 0; dclassEventCooldown = 4;
            }
        } else if (dclass > 0 && dclassEventCooldown == 0 && r.nextDouble() < (dclass >= 8 ? 0.24 : 0.12)) {
            dclassEvent = 1 + r.nextInt(5);
            dclassEventTicks = 2 + r.nextInt(3);
            log("ТРЕВОГА БЛОКА КЛАССА-D: " + dClassEventName(dclassEvent).toUpperCase(Locale.ROOT)
                    + ". До эскалации: " + dclassEventTicks + " цикла(ов). Откройте Персонал и отдайте приказ реагирования.");
        }
        if (mtfCooldown > 0) mtfCooldown--;
        if (alarmTicks > 0 && --alarmTicks == 0) { lockdown = false; log("Протокол изоляции автоматически завершён."); }
        if (incident == 0 && r.nextDouble() < 0.14) {
            if (r.nextBoolean()) {
                incident = 1; powerFailure = true;
                log("АВАРИЯ: отказ основного энергоблока! Освещение аварийное, безопасность снижена. Устраните аварию в меню Персонал.");
            } else {
                incident = 2; security = Math.max(0, security - 10);
                log("ИНЦИДЕНТ: обнаружены следы саботажа системы доступа. Безопасность снижена на 10%. Требуется расследование.");
            }
        }
        double threat = countCls(0) + countCls(1) * 3.0 + countCls(2) * 8.0;
        double chance = threat * 0.010 * (1 - effectiveSecurity() / 100.0 * 0.9) * (1 - Math.min(mtf, 10) * 0.05) * (lockdown ? 0.35 : 1.0);
        chance = Math.min(0.4, chance);
        if (threat > 0 && r.nextDouble() < chance) {
            int pick = r.nextInt(anomalies()), cell = -1;
            for (int i = 0; i < cells.length; i++) if (cells[i] != 0 && pick-- == 0) { cell = i; break; }
            if (cell >= 0) {
                breaches++; favor = Math.max(0, favor - 5);
                pending.add(new int[]{OP_BREACH, cell, 0});
                log("ПРОРЫВ СОДЕРЖАНИЯ: " + nameOf(cells[cell] - 1) + " вырвался из камеры!");
            }
        }
        favor = Math.max(0, Math.min(100, favor));
    }

    public String nextStep() {
        if (!has(0)) return "Шаг 1: Консоль → Постройки → Блок Класса-D (бесплатно).";
        if ((starter & 1) == 0) return "Шаг 2: Консоль → Персонал → заказать Класс-D (бесплатно).";
        if (staff() < 2) return "Шаг 3: Консоль → Персонал → наймите учёных (бесплатно).";
        if (!has(2)) return "Шаг 4: Консоль → Постройки → Сектор содержания I (бесплатно).";
        if (anomalies() == 0) return "Шаг 5: Консоль → Содержание → SCP-999 (бесплатно).";
        return "Дальше всё платно: исследуйте, расширяйтесь, держите контроль.";
    }

    // ---------- NBT ----------
    public NbtCompound toNbt() {
        NbtCompound n = new NbtCompound();
        n.putLong("money", money); n.putLong("lastIncome", lastIncome); n.putLong("lastUpkeep", lastUpkeep);
        n.putInt("sci", scientists); n.putInt("eng", engineers); n.putInt("dclass", dclass); n.putInt("mtf", mtf);
        n.putInt("security", security); n.putInt("research", research); n.putInt("level", level); n.putInt("favor", favor);
        n.putInt("day", day); n.putInt("o5Cooldown", o5Cooldown); n.putInt("experiments", experiments);
        n.putInt("breaches", breaches); n.putInt("dclassDead", dclassDead); n.putBoolean("welcomed", welcomed);
        n.putInt("dclassEvent", dclassEvent); n.putInt("dclassEventTicks", dclassEventTicks); n.putInt("dclassEventCooldown", dclassEventCooldown);
        n.putInt("powerLevel", powerLevel); n.putInt("alarmTicks", alarmTicks); n.putInt("incident", incident); n.putInt("mtfCooldown", mtfCooldown); n.putBoolean("lockdown", lockdown); n.putBoolean("powerFailure", powerFailure);
        n.putBoolean("baseBuilt", baseBuilt); n.putInt("starter", starter); n.putInt("sectors", sectors);
        n.putInt("constructionSector", constructionSector); n.putInt("constructionTicks", constructionTicks); n.putBoolean("constructionStarted", constructionStarted);
        n.putInt("style", style); n.putInt("wallLevel", wallLevel);
        n.putInt("bx", baseX); n.putInt("by", baseY); n.putInt("bz", baseZ);
        n.putIntArray("cells", cells);
        int[] doorState = new int[MAX_CELLS]; for (int i = 0; i < MAX_CELLS; i++) doorState[i] = cellOpen[i] ? 1 : 0;
        n.putIntArray("cellOpen", doorState);
        NbtList cn = new NbtList(); for (String s : customName) cn.add(NbtString.of(s)); n.put("cn", cn);
        NbtList cd = new NbtList(); for (int[] c : custom) cd.add(new NbtIntArray(c)); n.put("cd", cd);
        NbtList l = new NbtList(); for (String s : log) l.add(NbtString.of(s)); n.put("log", l);
        return n;
    }

    public static FoundationData fromNbt(NbtCompound n) {
        FoundationData d = new FoundationData();
        d.money = n.getLong("money"); d.lastIncome = n.getLong("lastIncome"); d.lastUpkeep = n.getLong("lastUpkeep");
        d.scientists = n.getInt("sci"); d.engineers = n.getInt("eng"); d.dclass = n.getInt("dclass"); d.mtf = n.getInt("mtf");
        d.security = n.getInt("security"); d.research = n.getInt("research"); d.level = Math.max(1, n.getInt("level")); d.favor = n.getInt("favor");
        d.day = Math.max(1, n.getInt("day")); d.o5Cooldown = n.getInt("o5Cooldown"); d.experiments = n.getInt("experiments");
        d.breaches = n.getInt("breaches"); d.dclassDead = n.getInt("dclassDead"); d.welcomed = n.getBoolean("welcomed");
        d.dclassEvent = Math.max(0, Math.min(5, n.getInt("dclassEvent"))); d.dclassEventTicks = Math.max(0, n.getInt("dclassEventTicks")); d.dclassEventCooldown = Math.max(0, n.getInt("dclassEventCooldown"));
        d.powerLevel = Math.max(1, Math.min(5, n.contains("powerLevel") ? n.getInt("powerLevel") : 1)); d.alarmTicks = n.getInt("alarmTicks"); d.incident = n.contains("incident") ? Math.max(0, Math.min(2, n.getInt("incident"))) : 0; d.mtfCooldown = n.getInt("mtfCooldown"); d.lockdown = n.getBoolean("lockdown"); d.powerFailure = n.getBoolean("powerFailure");
        d.baseBuilt = n.getBoolean("baseBuilt"); d.starter = n.getInt("starter"); d.sectors = n.getInt("sectors");
        d.constructionSector = n.contains("constructionSector") ? n.getInt("constructionSector") : -1;
        if (d.constructionSector < -1 || d.constructionSector >= Structures.SECS.length) d.constructionSector = -1;
        d.constructionTicks = Math.max(0, Math.min(1200, n.getInt("constructionTicks"))); d.constructionStarted = n.getBoolean("constructionStarted");
        d.style = n.getInt("style"); d.wallLevel = n.getInt("wallLevel");
        d.baseX = n.getInt("bx"); d.baseY = n.getInt("by"); d.baseZ = n.getInt("bz");
        int[] c = n.getIntArray("cells"); System.arraycopy(c, 0, d.cells, 0, Math.min(c.length, MAX_CELLS));
        int[] doors = n.getIntArray("cellOpen"); for (int i = 0; i < Math.min(doors.length, MAX_CELLS); i++) d.cellOpen[i] = doors[i] != 0;
        NbtList cn = n.getList("cn", NbtElement.STRING_TYPE); for (int i = 0; i < cn.size(); i++) d.customName.add(cn.getString(i));
        NbtList cd = n.getList("cd", NbtElement.INT_ARRAY_TYPE); for (int i = 0; i < cd.size(); i++) d.custom.add(cd.get(i) instanceof NbtIntArray a ? a.getIntArray() : new int[]{0, 0, 100});
        NbtList l = n.getList("log", NbtElement.STRING_TYPE); for (int i = 0; i < l.size(); i++) d.log.add(l.getString(i));
        return d;
    }
}
