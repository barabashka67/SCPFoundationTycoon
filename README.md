# SCP: Foundation Tycoon v1.2 (Fabric 1.20.1)

## Сборка
Нужны: JDK 17+, Gradle 8.5+, Python 3.10+.  Windows: `build_all.bat`  ·  Linux/macOS: `./build_all.sh`
Результат: `launcher/dist/SCP-Foundation-Launcher.exe` (мод вшит).
Для разработки: `cd mod && gradle build`, jar в `launcher/mods/`, затем `python launcher/launcher.py`.

## Игра
1. Мир создаётся автоматически; на ровной местности в 70–170 блоках от спавна строится база (стрелка «База: N м» в HUD).
2. Консоль Директора (штаб на севере базы) или клавиша K. Бесплатные стартовые шаги подсказывает вкладка «Обзор».
3. Постройки → сектора. Содержание → заказ SCP (появляется у ворот, группа ведёт в камеру). Персонал → вертолёт с Классом-D.
4. Маяк содержания: ПКМ по дикой аномалии, найденной в мире. Лаборатория: создание собственных SCP.
5. Камера наблюдения в камере удерживает SCP-173; сломали — прорыв.

## Команды для теста (/scp help)
money|research|level|favor <n> · fullbase · spawn <scp> · cell <scp> · wild · npc <роль 0-4> <n> · heli · breach · tp · rebuild · reset · list

## Лаунчер
Скачивает Java 17 (Mojang), Minecraft, Fabric, Fabric API; офлайн или Microsoft (нужен свой Azure Client ID).

## Сборка без установки Java/Gradle
Загрузите проект на GitHub: вкладка Actions → build → готовый `SCP-Foundation-Launcher.exe` в Artifacts (файл `.github/workflows/build.yml`).
