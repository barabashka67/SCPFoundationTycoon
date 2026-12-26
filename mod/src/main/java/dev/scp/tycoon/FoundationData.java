package dev.scp.tycoon;

import net.minecraft.nbt.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** Состояние Фонда игрока + экономика и правила. Мировые эффекты уходят в очередь pending. */
public class FoundationData {
    public static final int CYCLE_TICKS = 400;      // 1 «день» = 20 секунд
    public static final int MAX_CELLS = 18, MAX_LEVEL = 10;
    public static final String[] ALERTS = {"Зелёная", "Жёлтая", "Оранжевая", "Красная"};
    public static final String[] TECH = {"Резервный генератор", "Усиленные камеры", "Бронешлюзы", "Полевая медицина", "Финансовый отдел", "Протокол тревоги", "Дроны-разведчики", "Нейтрализаторы"};
    public static final String[] TECH_TIP = {"Блэкаут короче на 3 дня", "SCP-173 реже прорывается без камеры", "-20% шанс прорыва", "-10% смертности Класса-D", "+15% доход", "Красная тревога эффективнее", "+15% успех экспедиций", "Побеждённый SCP возвращается раньше"};

    // операции для мира (не сохраняются): {тип, a, b}
    public static final int OP_HELI = 1, OP_BUILD = 2, OP_SCP = 3, OP_NPC = 4, OP_REMOVE_NPC = 5, OP_BREACH = 6, OP_REBUILD = 7, OP_ITEM = 8,
            OP_EXPERIMENT = 9, OP_EVENT = 10, OP_DOORS = 11, OP_CAMERA = 12, OP_FIGHT = 13, OP_VIEW = 14;
    public static final int EV_BLACKOUT = 1, EV_FIRE = 2, EV_RIOT = 3, EV_INSPECT = 4, EV_CAMERA = 5, EV_RAID = 6;
    public final transient List<int[]> pending = new ArrayList<>();

    public long money = 250_000, lastIncome, lastUpkeep;
    public int scientists, engineers, dclass, mtf, security = 40, research, level = 1, favor = 50;
    public int day = 1, o5Cooldown, experiments, breaches, dclassDead;
    public int secrecy = 80, morale = 70, discipline = 50, alert, tech;
    public boolean welcomed, baseBuilt, sandbox;
    public int starter, sectors, building, style;
    public int baseX, baseY, baseZ;
    public int[] cells = new int[MAX_CELLS];      // 0 = пусто, иначе код SCP + 1
    public int[] cellStat = new int[MAX_CELLS];   // 0 пусто, 1 в камере, 2 прорыв, 3 доставка (для меню)
    public long doors;                            // бит 2*i и 2*i+1: шлюзы камеры i открыты
    public int outage, fire, riot;                // сколько «дней» ещё длится событие
    public int objective, questType, questProg, questGoal, questDeadline, questsDone, noBreachDays, staffAtQuest;
    public long questReward;
    public boolean cutscenes = true;
    public int missionEnd, contractCls, contractCount, contractDeadline;
    public long contractReward;
    public final List<String> customName = new ArrayList<>();
    public final List<int[]> custom = new ArrayList<>();
    public final List<String> log = new ArrayList<>();

    // ---------- производные ----------
    public int staff() { return scientists + engineers; }
    public boolean has(int s) { return (sectors & (1 << s)) != 0; }
    public boolean tech(int t) { return sandbox || (tech & (1 << t)) != 0; }
    public int contSectors() { return (has(2) ? 1 : 0) + (has(3) ? 1 : 0) + (has(4) ? 1 : 0); }
    public int cellSlots() { return contSectors() * 6; }
    public int anomalies() { int n = 0; for (int c : cells) if (c != 0) n++; return n; }
    public int capacity() { return Math.min(cellSlots(), 3 + 2 * level); }
    public int maxStaff() { return 6 + 6 * level; }
    public int maxDClass() { return has(0) ? 24 + 12 * level : 0; }
    public int maxMtf() { return has(6) ? 2 + level : 0; }
    public int guards() { return Math.min(14, 2 + (has(5) ? 4 : 0) + security / 20); }
    public long levelCost() { return 100L * level * level * level; }
    public long securityCost() { return 40_000L + security * 2_000L; }
    public boolean cellDoor(int cell, int door) { return (doors & (1L << (cell * 2 + door))) != 0; }
    public void setDoor(int cell, int door, boolean open) { if (open) doors |= 1L << (cell * 2 + door); else doors &= ~(1L << (cell * 2 + door)); }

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
        double scale = (1 + 0.12 * (level - 1)) * (1 + staff() * 0.01) * (has(7) ? 1.15 : 1.0) * (tech(4) ? 1.15 : 1.0) * (0.7 + morale / 200.0);
        if (alert >= 3) scale *= 0.8;
        if (outage > 0) scale *= 0.6;
        return (long) (base * scale) + 2_000;
    }
    public long upkeep() {
        int secs = Integer.bitCount(sectors);
        double lv = 1 + 0.06 * (level - 1);
        return (long) ((scientists * 400L + engineers * 350L + dclass * 50L + mtf * 1_200L + anomalies() * 600L + guards() * 300L) * lv) + secs * 400L * level;
    }
    public static String fmt(long v) { return String.format(Locale.US, "$%,d", v); }

    public void log(String s) { log.add("[День " + day + "] " + s); while (log.size() > 50) log.remove(0); }
    private boolean pay(long c) { if (sandbox) return true; if (money < c) { log("Недостаточно средств: нужно " + fmt(c)); return false; } money -= c; return true; }
    private boolean free(int bit) { if ((starter & (1 << bit)) == 0) { starter |= 1 << bit; return true; } return false; }
    private boolean tierOk(int t, String what) { if (!sandbox && level < t) { log(what + " требует уровень Фонда " + t + "."); return false; } return true; }

    // ---------- действия ----------
    public void act(int a, int arg) {
        switch (a) {
            case 0 -> orderDClass();
            case 1 -> hireStaff(arg);
            case 2 -> hireMtf();
            case 3 -> upgradeSecurity();
            case 4 -> buyScp(arg);
            case 5 -> startExperiment(arg);
            case 6 -> upgradeLevel();
            case 7 -> requestO5();
            case 8 -> buildSector(arg);
            case 9 -> setStyle(arg);
            case 10 -> buyItem(0, 20_000);
            case 11 -> buyItem(1, 5_000);
            case 13 -> researchTech(arg);
            case 14 -> setAlert(arg);
            case 15 -> startMission();
            case 16 -> takeContract();
            case 17 -> bonusPay();
            case 18 -> discipline();
            case 19 -> restartGenerator();
            case 20 -> { sandbox = !sandbox; log(sandbox ? "Режим: ПЕСОЧНИЦА (без ограничений)." : "Режим: КАМПАНИЯ."); }
            case 21 -> toggleDoor(arg / 2, arg % 2);
            case 22 -> lockdownCell(arg);
            case 23 -> suppressRiot();
            case 24 -> { if (arg >= 0 && arg < MAX_CELLS) pending.add(new int[]{OP_CAMERA, arg, 0}); }
            case 25 -> startFight(arg / 100, arg % 100);
            case 28 -> { if (arg >= 0 && arg < MAX_CELLS && cells[arg] != 0) pending.add(new int[]{OP_VIEW, arg, 0}); }
            case 26 -> { cutscenes = !cutscenes; log(cutscenes ? "Катсцены включены." : "Катсцены выключены."); }
            case 27 -> { if (questType > 0) { questType = 0; favor = Math.max(0, favor - 1); log("Задание отменено."); } }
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
        boolean fr = (starter & 8) == 0 && staff() < 2;
        if (!fr && !pay(role == 4 ? 12_000 : 15_000)) return;
        if (fr && staff() == 1) starter |= 8;
        if (role == 4) engineers++; else scientists++;
        pending.add(new int[]{OP_NPC, role == 4 ? 4 : 0, 1});
        log((role == 4 ? "Нанят инженер. " : "Нанят учёный. ") + "Штат: " + staff());
    }

    private void hireMtf() {
        if (mtf >= maxMtf()) { log(has(6) ? "Лимит отрядов МОГ." : "Постройте Базу МОГ."); return; }
        if (!pay(100_000)) return;
        mtf++; pending.add(new int[]{OP_NPC, 3, 2});
        log("Отряд МОГ сформирован. Отрядов: " + mtf);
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
        if ((building & (1 << idx)) != 0) { log("«" + s.name + "» уже строится."); return; }
        if (!tierOk(s.tier, "«" + s.name + "»")) return;
        boolean fr = (idx == 0 && free(1)) || (idx == 2 && free(2));
        if (!fr && !pay(s.cost)) return;
        building |= 1 << idx; pending.add(new int[]{OP_BUILD, idx, 0});
        log("Строительная бригада выехала: " + s.name + (fr ? " (бесплатно)" : "") + ". Зона огорожена.");
    }

    private void setStyle(int st) {
        if (st == style) return;
        if (!pay(40_000)) return;
        style = st; pending.add(new int[]{OP_REBUILD, 0, 0}); log("Оформление базы изменено.");
    }

    private void buyScp(int code) {
        if (!tierOk(tierOf(code), nameOf(code))) return;
        if (cellSlots() == 0) { log("Нет сектора содержания. Постройте его."); return; }
        if (!sandbox && anomalies() >= capacity()) { log("Нет свободных камер (" + capacity() + "). Повысьте уровень или постройте сектор."); return; }
        int cell = -1;
        for (int i = 0; i < cellSlots(); i++) if (cells[i] == 0) { cell = i; break; }
        if (cell < 0) { log("Нет свободных камер."); return; }
        boolean fr = code == 5 && free(4);
        if (!fr && !pay(costOf(code))) return;
        cells[cell] = code + 1; cellStat[cell] = 3;
        pending.add(new int[]{OP_SCP, code, cell});
        log("Заказана доставка аномалии: " + nameOf(code) + (fr ? " (бесплатно)" : ""));
    }

    // ---------- опыты ----------
    private void startExperiment(int cell) {
        if (cell < 0 || cell >= MAX_CELLS || cells[cell] == 0) { log("В этой камере нет аномалии."); return; }
        if (cellStat[cell] != 1) { log("Объект сейчас недоступен для опытов."); return; }
        if (dclass < 1) { log("Нет Класса-D для опыта."); return; }
        if (outage > 0) { log("Блэкаут: шлюзы обесточены."); return; }
        if (alert >= 2) { log("Опыты запрещены при оранжевой/красной тревоге."); return; }
        pending.add(new int[]{OP_EXPERIMENT, cell, 0});
        log("Опыт назначен: " + nameOf(cells[cell] - 1) + ". Врач выводит Класс-D.");
    }

    // ---------- бои SCP ----------
    private void startFight(int a, int b) {
        if (!has(9)) { log("Постройте Арену боёв."); return; }
        if (a == b || a < 0 || b < 0 || a >= MAX_CELLS || b >= MAX_CELLS || cells[a] == 0 || cells[b] == 0) { log("Выберите двух разных бойцов."); return; }
        if (cellStat[a] != 1 || cellStat[b] != 1) { log("Бойцы должны находиться в камерах."); return; }
        if (outage > 0) { log("Блэкаут: арена обесточена."); return; }
        if (alert >= 2) { log("Бои запрещены при оранжевой/красной тревоге."); return; }
        if (!pay(20_000)) return;
        pending.add(new int[]{OP_FIGHT, a, b});
        log("Бой назначен: " + nameOf(cells[a] - 1) + " против " + nameOf(cells[b] - 1) + ".");
    }

    /** winner: 0 — первый, 1 — второй, -1 — ничья. */
    public void fightResult(int codeA, int codeB, int winner) {
        int cls = Math.max(clsOf(codeA), clsOf(codeB));
        int rp = 8 + cls * 10; long gain = 30_000L + cls * 40_000L;
        research += rp; money += gain; experiments++; secrecy = Math.max(0, secrecy - 2); favor = Math.min(100, favor + 2); questEvent(2);
        log(winner < 0 ? "Бой завершён вничью. +" + rp + " ОИ, " + fmt(gain)
                : "Победил " + nameOf(winner == 0 ? codeA : codeB) + ". +" + rp + " ОИ, " + fmt(gain));
    }

    // ---------- побочные задания ----------
    public static final String[] QUEST = {"", "Проведите опытов: ", "Проведите боёв SCP на арене: ", "Продержитесь без прорывов (дней): ", "Накопите баланс: $",
        "Нанимайте новых сотрудников: ", "Захватите маяком аномалий: ", "Поднимите безопасность до: "};
    public void questEvent(int type) { if (questType == type && type != 4 && type != 7) questProg++; }
    public String questText() {
        if (questType == 0) return "Побочное задание: нет (выдаётся Советом О5 после 3-й директивы)";
        long prog = questType == 4 ? money : questType == 7 ? security : questType == 5 ? Math.max(0, staff() - staffAtQuest) : questType == 3 ? noBreachDays : questProg;
        String goal = questType == 4 ? fmt(questGoal) : String.valueOf(questGoal);
        return "Задание: " + QUEST[questType] + goal + "  [" + (questType == 4 ? fmt(prog) : prog) + "]  до дня " + questDeadline + "  → " + fmt(questReward);
    }
    private void newQuest() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int t = 1 + r.nextInt(7);
        if (t == 2 && !has(9)) t = 1;
        if (t == 6 && !has(2)) t = 1;
        questType = t; questProg = 0; noBreachDays = 0; staffAtQuest = staff();
        questGoal = switch (t) { case 1 -> 2 + r.nextInt(3) + level / 3; case 2 -> 1 + r.nextInt(2); case 3 -> 6 + r.nextInt(5); case 4 -> (int) Math.max(300_000, money + 200_000L * level); case 5 -> 2 + r.nextInt(2); case 6 -> 1; default -> Math.min(95, security + 10); };
        questDeadline = day + 18 + r.nextInt(12);
        questReward = (long) (40_000 + 25_000L * level + (t == 4 ? 120_000 : 0));
        log("НОВОЕ ЗАДАНИЕ: " + QUEST[t] + (t == 4 ? fmt(questGoal) : questGoal) + " до дня " + questDeadline + ". Награда " + fmt(questReward));
    }
    private void checkQuest() {
        if (questType == 0) { if (objective >= 3 && ThreadLocalRandom.current().nextDouble() < 0.22) newQuest(); return; }
        boolean done = switch (questType) {
            case 3 -> noBreachDays >= questGoal; case 4 -> money >= questGoal; case 5 -> staff() - staffAtQuest >= questGoal; case 7 -> security >= questGoal;
            default -> questProg >= questGoal;
        };
        if (done) { money += questReward; research += 8 + level * 2; favor = Math.min(100, favor + 3); questsDone++; log("Задание выполнено! +" + fmt(questReward) + ", +" + (8 + level * 2) + " ОИ."); questType = 0; }
        else if (day > questDeadline) { favor = Math.max(0, favor - 3); log("Задание провалено: срок истёк."); questType = 0; }
    }

    // ---------- директивы Совета О5 (сюжет кампании) ----------
    public static final String[] OBJ = {
        "Постройте Блок Класса-D", "Постройте Сектор содержания I", "Поместите в камеру первую аномалию", "Проведите 3 опыта",
        "Достигните 3 уровня Фонда", "Содержите 3 аномалии одновременно", "Постройте Лаборатории", "Переживите первый прорыв содержания",
        "Содержите объект класса Keter", "Достигните 7 уровня и 8 аномалий"};
    public static final String[] OBJ_STORY = {
        "О5: «Фонд начинается с тюрьмы для расходного материала. Не привязывайтесь.»",
        "О5: «Содержание — наш долг. Надёжные шлюзы важнее красивых отчётов.»",
        "О5: «Первый объект на месте. Мир не должен о нём узнать.»",
        "О5: «Науку нельзя делать без жертв. Но считайте их.»",
        "О5: «Ваш допуск растёт. Растёт и ответственность.»",
        "О5: «Три объекта под контролем. Следите за их аппетитами.»",
        "О5: «Лаборатории открыты. Теперь знания, а не страх, — наше оружие.»",
        "О5: «Побег — не провал, если вы сумели его скрыть и исправить.»",
        "О5: «Keter в камере. Вы либо безумец, либо гений.»",
        "О5: «Фонд выстоял. Совет доверяет вам. Но SCP никогда не спят.»"};
    private boolean objDone(int i) {
        return switch (i) {
            case 0 -> has(0); case 1 -> has(2); case 2 -> anomalies() >= 1; case 3 -> experiments >= 3; case 4 -> level >= 3;
            case 5 -> anomalies() >= 3; case 6 -> has(1); case 7 -> breaches >= 1; case 8 -> countCls(2) >= 1; case 9 -> level >= 7 && anomalies() >= 8;
            default -> false;
        };
    }
    public String objectiveText() { return objective >= OBJ.length ? "Все директивы выполнены. Играйте свободно." : "Директива " + (objective + 1) + "/" + OBJ.length + ": " + OBJ[objective]; }
    private void checkObjective() {
        if (objective < OBJ.length && objDone(objective)) {
            long reward = 60_000L * (objective + 1);
            money += reward; favor = Math.min(100, favor + 3);
            log(OBJ_STORY[objective] + " Награда " + fmt(reward));
            objective++;
            if (objective >= OBJ.length) { favor = 100; log("ФИНАЛ КАМПАНИИ: Фонд стабилен. Совет О5 доверяет вам полностью."); }
        }
    }

    /** Результат опыта (вызывается после «живой» сцены). */
    public void finishExperiment(int code, boolean died) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        int cls = clsOf(code);
        double mult = (1 + staff() * 0.01) * (has(1) ? 1.25 : 1.0);
        int rp = (int) ((new int[]{4, 10, 25}[cls] + r.nextInt(5)) * mult);
        long gain = (long) (new long[]{8_000, 25_000, 70_000}[cls] * (1 + 0.08 * (level - 1)));
        experiments++; research += rp; money += gain; favor = Math.min(100, favor + 1); questEvent(1);
        if (died) { dclass--; dclassDead++; log("Опыт с " + nameOf(code) + ": Класс-D погиб. +" + rp + " ОИ, " + fmt(gain)); }
        else log("Опыт с " + nameOf(code) + ": субъект выжил. +" + rp + " ОИ, " + fmt(gain));
    }

    public double mortality(int code) {
        double m = new double[]{0.25, 0.50, 0.80}[clsOf(code)] - level * 0.02 - security * 0.0015 - (has(8) ? 0.08 : 0) - (tech(3) ? 0.10 : 0);
        return Math.max(0.05, m);
    }

    // ---------- развитие ----------
    private void upgradeLevel() {
        if (level >= MAX_LEVEL) { log("Достигнут максимальный уровень Фонда."); return; }
        if (!sandbox && research < levelCost()) { log("Нужно " + levelCost() + " очков исследований."); return; }
        if (!sandbox) research -= levelCost();
        level++; log("Фонд расширен до уровня " + level + "!");
    }

    private void researchTech(int t) {
        if (t < 0 || t >= TECH.length) return;
        if ((tech & (1 << t)) != 0) { log("«" + TECH[t] + "» уже изучено."); return; }
        int cost = 60 + 40 * t;
        if (!sandbox && research < cost) { log("Для «" + TECH[t] + "» нужно " + cost + " ОИ."); return; }
        if (!sandbox) research -= cost;
        tech |= 1 << t; log("Технология изучена: " + TECH[t] + ".");
    }

    private void requestO5() {
        if (o5Cooldown > 0) { log("Совет О5 не принимает запросы ещё " + o5Cooldown + " дн."); return; }
        if (favor < 20) { favor = Math.max(0, favor - 2); log("Совет О5 отклонил запрос."); return; }
        long grant = favor * 3_000L * level; money += grant; favor -= 12; o5Cooldown = 8;
        log("Совет О5 выделил финансирование: " + fmt(grant));
    }

    private void takeContract() {
        if (contractCount > 0) { log("Контракт уже взят."); return; }
        if (favor < 15) { log("Совет О5 не доверяет вам контракты."); return; }
        ThreadLocalRandom r = ThreadLocalRandom.current();
        contractCls = Math.min(2, r.nextInt(Math.max(1, Math.min(3, (level + 1) / 2 + 1))));
        contractCount = 1 + r.nextInt(2 + level / 3);
        contractDeadline = day + 25 + contractCount * 6;
        contractReward = (long) contractCount * new long[]{120_000, 350_000, 900_000}[contractCls];
        log("КОНТРАКТ О5: содержать " + contractCount + " × " + Scp.CLS_NAMES[contractCls] + " до дня " + contractDeadline + ". Награда " + fmt(contractReward));
    }

    private void startMission() {
        if (missionEnd > 0) { log("Экспедиция уже в пути."); return; }
        if (mtf < 1) { log("Нужен хотя бы один отряд МОГ."); return; }
        if (!pay(80_000)) return;
        missionEnd = day + 12; log("Отряд МОГ вылетел на поиск аномалии. Возвращение к дню " + missionEnd + ".");
        pending.add(new int[]{OP_HELI, 0, 1});
    }

    private void bonusPay() {
        long c = 5_000L * Math.max(1, staff() + guards());
        if (!pay(c)) return;
        morale = Math.min(100, morale + 15); log("Выплачена премия персоналу (" + fmt(c) + "). Мораль: " + morale + "%");
    }

    private void discipline() {
        if (!pay(20_000)) return;
        discipline = Math.min(100, discipline + 15); morale = Math.max(0, morale - 4);
        log("Усилен режим и дисциплина. Дисциплина: " + discipline + "%");
    }

    private void setAlert(int lvl) {
        lvl = Math.max(0, Math.min(3, lvl));
        if (lvl == alert) return;
        alert = lvl; log("Уровень тревоги: " + ALERTS[alert] + ".");
        if (alert >= 2) { for (int c = 0; c < MAX_CELLS; c++) { setDoor(c, 0, false); setDoor(c, 1, false); } pending.add(new int[]{OP_DOORS, 0, 0}); }
    }

    private void restartGenerator() {
        if (outage <= 0) { log("Электроснабжение в норме."); return; }
        if (!pay(60_000)) return;
        outage = 0; log("Резервный генератор запущен. Питание восстановлено.");
    }

    private void toggleDoor(int cell, int door) {
        if (cell < 0 || cell >= MAX_CELLS || cells[cell] == 0) return;
        if (outage > 0) { log("Блэкаут: шлюзы не отвечают."); return; }
        if (alert >= 2 && !cellDoor(cell, door)) { log("Тревога: шлюзы заблокированы."); return; }
        boolean open = !cellDoor(cell, door);
        if (open && cellDoor(cell, 1 - door)) { log("Нельзя открыть оба шлюза одновременно!"); return; }
        setDoor(cell, door, open); pending.add(new int[]{OP_DOORS, cell, 0});
        log("Шлюз " + (door + 1) + " камеры " + (cell + 1) + (open ? " открыт." : " закрыт."));
    }

    private void lockdownCell(int cell) {
        if (cell < 0 || cell >= MAX_CELLS) return;
        setDoor(cell, 0, false); setDoor(cell, 1, false); pending.add(new int[]{OP_DOORS, cell, 0});
        log("Камера " + (cell + 1) + " заблокирована.");
    }

    private void suppressRiot() {
        if (riot <= 0) { log("Бунта нет."); return; }
        if (!pay(40_000)) return;
        riot = 0; pending.add(new int[]{OP_EVENT, -EV_RIOT, 0}); log("МОГ подавили бунт Класса-D.");
    }

    public void createCustom(String name, int base, int cls, int scale) {
        name = name.trim();
        if (name.isEmpty()) { log("Введите название аномалии."); return; }
        if (name.length() > 24) name = name.substring(0, 24);
        if (custom.size() >= 12) { log("Лимит собственных аномалий (12)."); return; }
        if (!sandbox && research < 30) { log("Для разработки нужно 30 ОИ."); return; }
        if (!pay(150_000)) return;
        if (!sandbox) research -= 30;
        customName.add(name); custom.add(new int[]{Math.floorMod(base, Scp.values().length), Math.max(0, Math.min(2, cls)), Math.max(50, Math.min(220, scale))});
        log("Разработана аномалия «" + name + "». Она добавлена в каталог содержания.");
    }

    // ---------- цикл («день») ----------
    public void runCycle() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        day++;
        lastIncome = income(); lastUpkeep = upkeep();
        money += lastIncome - lastUpkeep;
        if (money < 0) { money = 0; security = Math.max(0, security - 5); morale = Math.max(0, morale - 8); favor = Math.max(0, favor - 3); log("Бюджет исчерпан! Безопасность и мораль падают."); }
        if (o5Cooldown > 0) o5Cooldown--;
        if (outage > 0) { outage--; if (outage == 0) log("Электроснабжение восстановлено."); }
        if (fire > 0) { fire--; if (fire == 0) log("Пожар потушен."); }
        if (riot > 0) { riot--; if (riot == 0) { favor = Math.max(0, favor - 8); secrecy = Math.max(0, secrecy - 10); log("Бунт затянулся: потери и утечка информации!"); } }
        morale = Math.max(0, Math.min(100, morale + (morale > 70 ? -1 : 0)));
        if (alert > 0 && r.nextDouble() < 0.15) { alert--; log("Тревога снижена: " + ALERTS[alert] + "."); }

        // экспедиция
        if (missionEnd > 0 && day >= missionEnd) {
            missionEnd = 0;
            double p = 0.55 + security * 0.002 + (tech(6) ? 0.15 : 0);
            if (r.nextDouble() < p && anomalies() < capacity() && cellSlots() > 0) {
                List<Integer> ok = new ArrayList<>();
                for (int i = 0; i < Scp.values().length; i++) if (Scp.base(i).tier <= level + 1) ok.add(i);
                int code = ok.get(r.nextInt(ok.size())), cell = -1;
                for (int i = 0; i < cellSlots(); i++) if (cells[i] == 0) { cell = i; break; }
                if (cell >= 0) { cells[cell] = code + 1; cellStat[cell] = 3; pending.add(new int[]{OP_SCP, code, cell}); favor = Math.min(100, favor + 3);
                    log("Экспедиция успешна! Захвачен " + nameOf(code) + ", его везут в камеру."); }
            } else if (r.nextDouble() < 0.5 && mtf > 0) { mtf--; log("Экспедиция провалена: потерян отряд МОГ."); }
            else log("Экспедиция вернулась ни с чем.");
        }
        // контракт
        if (contractCount > 0) {
            if (countCls(contractCls) >= contractCount) { money += contractReward; favor = Math.min(100, favor + 8); log("Контракт выполнен! Награда " + fmt(contractReward)); contractCount = 0; }
            else if (day > contractDeadline) { favor = Math.max(0, favor - 10); log("Контракт провален."); contractCount = 0; }
        }

        // прорыв
        double threat = countCls(0) + countCls(1) * 3.0 + countCls(2) * 8.0;
        double chance = threat * 0.010 * (1 - security / 100.0 * 0.9) * (1 - Math.min(mtf, 10) * 0.05) * (tech(2) ? 0.8 : 1.0)
                * (alert >= 3 ? 0.75 : 1.0) * (1.0 + (50 - morale) / 200.0);
        chance = Math.min(0.4, Math.max(0, chance));
        if (threat > 0 && r.nextDouble() < chance) {
            int pick = r.nextInt(anomalies()), cell = -1;
            for (int i = 0; i < cells.length; i++) if (cells[i] != 0 && pick-- == 0) { cell = i; break; }
            if (cell >= 0 && cellStat[cell] == 1) {
                breaches++; noBreachDays = 0; favor = Math.max(0, favor - 5); secrecy = Math.max(0, secrecy - 3);
                alert = Math.max(alert, 2);
                pending.add(new int[]{OP_BREACH, cell, 0});
                log("ПРОРЫВ СОДЕРЖАНИЯ: " + nameOf(cells[cell] - 1) + " вырвался из камеры!");
            }
        }
        // случайные события
        double evBase = 0.05 + (50 - discipline) * 0.001 + (60 - morale) * 0.001;
        if (baseBuilt && level >= 2 && r.nextDouble() < evBase) {
            int ev = new int[]{EV_BLACKOUT, EV_FIRE, EV_RIOT, EV_INSPECT, EV_CAMERA, EV_RAID}[r.nextInt(level >= 3 ? 6 : 5)];
            startEvent(ev);
        }
        checkObjective(); checkQuest();
        noBreachDays++;
        if (day % 30 == 0 && favor >= 30) { long g = (long) (25_000L * level * (favor / 50.0)); money += g; log("Квартальный грант Совета О5: " + fmt(g)); }
        favor = Math.max(0, Math.min(100, favor));
    }

    /** Применяет событие к данным и ставит мировую часть в очередь. */
    public void startEvent(int ev) {
        switch (ev) {
            case EV_RAID -> { alert = 3; log("ТРЕВОГА: Повстанцы Хаоса атакуют базу!"); }
            case EV_BLACKOUT -> { outage = Math.max(2, 6 - engineers - (tech(0) ? 3 : 0)); alert = Math.max(alert, 1); log("БЛЭКАУТ! Отключено питание, шлюзы и камеры не работают (" + outage + " дн.)."); }
            case EV_FIRE -> { if (has(7)) { fire = Math.max(2, 4 - engineers); log("ПОЖАР в электростанции! Ущерб растёт."); money = Math.max(0, money - 30_000); alert = Math.max(alert, 1); } }
            case EV_RIOT -> { if (dclass >= 4 && has(0)) { riot = 6; alert = 3; log("БУНТ КЛАССА-D! Заключённые напали на персонал. Нужна охрана или подавление!"); } }
            case EV_INSPECT -> {
                if (secrecy < 40 || security < 50) { money = Math.max(0, money - 80_000); favor = Math.max(0, favor - 6); log("ПРОВЕРКА О5: нарушения режима секретности. Штраф."); }
                else { favor = Math.min(100, favor + 6); log("ПРОВЕРКА О5 пройдена успешно. Доверие растёт."); }
            }
            case EV_CAMERA -> { int c = anomalies() > 0 ? 0 : -1; if (c >= 0) { log("Одна из камер наблюдения вышла из строя!"); } }
            default -> { }
        }
        pending.add(new int[]{OP_EVENT, ev, 0});
    }

    /** Стартовая цепочка завершена: блок D, доставка, два сотрудника, сектор содержания и первый SCP. */
    private boolean starterDone() {
        return has(0)
                && (starter & 1) != 0
                && staff() >= 2
                && has(2)
                && anomalies() > 0;
    }

    public String nextStep() {
        if (starterDone()) return objectiveText();
        if (!has(0)) return "Шаг 1: Консоль → Постройки → Блок Класса-D (бесплатно).";
        if ((starter & 1) == 0) return "Шаг 2: Персонал → заказать Класс-D вертолётом (бесплатно).";
        if (staff() < 2) return "Шаг 3: Персонал → наймите двух учёных (бесплатно).";
        if (!has(2)) return "Шаг 4: Постройки → Содержание I (бесплатно).";
        if (anomalies() == 0) return "Шаг 5: Содержание → SCP-999 (бесплатно).";
        return "Дальше всё платно. Лифт на базе — ПКМ по блоку лифта.";
    }

    // ---------- NBT ----------
    public NbtCompound toNbt() {
        NbtCompound n = new NbtCompound();
        n.putLong("money", money); n.putLong("lastIncome", lastIncome); n.putLong("lastUpkeep", lastUpkeep);
        n.putInt("sci", scientists); n.putInt("eng", engineers); n.putInt("dclass", dclass); n.putInt("mtf", mtf);
        n.putInt("security", security); n.putInt("research", research); n.putInt("level", level); n.putInt("favor", favor);
        n.putInt("day", day); n.putInt("o5Cooldown", o5Cooldown); n.putInt("experiments", experiments);
        n.putInt("breaches", breaches); n.putInt("dclassDead", dclassDead); n.putBoolean("welcomed", welcomed);
        n.putInt("secrecy", secrecy); n.putInt("morale", morale); n.putInt("discipline", discipline); n.putInt("alert", alert); n.putInt("tech", tech);
        n.putBoolean("baseBuilt", baseBuilt); n.putBoolean("sandbox", sandbox);
        n.putInt("starter", starter); n.putInt("sectors", sectors); n.putInt("building", building); n.putInt("style", style);
        n.putInt("bx", baseX); n.putInt("by", baseY); n.putInt("bz", baseZ);
        n.putIntArray("cells", cells); n.putIntArray("cellStat", cellStat); n.putLong("doors", doors);
        n.putInt("objective", objective); n.putInt("qType", questType); n.putInt("qProg", questProg); n.putInt("qGoal", questGoal); n.putInt("qDead", questDeadline); n.putInt("qDone", questsDone); n.putInt("nbd", noBreachDays); n.putInt("qStaff", staffAtQuest); n.putLong("qRew", questReward); n.putBoolean("cuts", cutscenes); n.putInt("outage", outage); n.putInt("fire", fire); n.putInt("riot", riot);
        n.putInt("missionEnd", missionEnd); n.putInt("cCls", contractCls); n.putInt("cCount", contractCount); n.putInt("cDead", contractDeadline); n.putLong("cReward", contractReward);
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
        d.secrecy = n.contains("secrecy") ? n.getInt("secrecy") : 80; d.morale = n.contains("morale") ? n.getInt("morale") : 70;
        d.discipline = n.contains("discipline") ? n.getInt("discipline") : 50; d.alert = n.getInt("alert"); d.tech = n.getInt("tech");
        d.baseBuilt = n.getBoolean("baseBuilt"); d.sandbox = n.getBoolean("sandbox");
        d.starter = n.getInt("starter"); d.sectors = n.getInt("sectors"); d.building = n.getInt("building"); d.style = n.getInt("style");
        d.baseX = n.getInt("bx"); d.baseY = n.getInt("by"); d.baseZ = n.getInt("bz");
        int[] c = n.getIntArray("cells"); System.arraycopy(c, 0, d.cells, 0, Math.min(c.length, MAX_CELLS));
        int[] cs = n.getIntArray("cellStat"); System.arraycopy(cs, 0, d.cellStat, 0, Math.min(cs.length, MAX_CELLS));
        d.objective = n.getInt("objective"); d.questType = n.getInt("qType"); d.questProg = n.getInt("qProg"); d.questGoal = n.getInt("qGoal"); d.questDeadline = n.getInt("qDead"); d.questsDone = n.getInt("qDone"); d.noBreachDays = n.getInt("nbd"); d.staffAtQuest = n.getInt("qStaff"); d.questReward = n.getLong("qRew"); d.cutscenes = !n.contains("cuts") || n.getBoolean("cuts"); d.doors = n.getLong("doors"); d.outage = n.getInt("outage"); d.fire = n.getInt("fire"); d.riot = n.getInt("riot");
        d.missionEnd = n.getInt("missionEnd"); d.contractCls = n.getInt("cCls"); d.contractCount = n.getInt("cCount");
        d.contractDeadline = n.getInt("cDead"); d.contractReward = n.getLong("cReward");
        NbtList cn = n.getList("cn", NbtElement.STRING_TYPE); for (int i = 0; i < cn.size(); i++) d.customName.add(cn.getString(i));
        NbtList cd = n.getList("cd", NbtElement.INT_ARRAY_TYPE); for (int i = 0; i < cd.size(); i++) d.custom.add(cd.get(i) instanceof NbtIntArray a ? a.getIntArray() : new int[]{0, 0, 100});
        NbtList l = n.getList("log", NbtElement.STRING_TYPE); for (int i = 0; i < l.size(); i++) d.log.add(l.getString(i));
        return d;
    }
}
