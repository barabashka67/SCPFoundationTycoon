# SCP: Foundation Tycoon v2.2

**Minecraft 1.20.1 · Fabric · Java 17 · Windows launcher (.NET 8)**

## Структура проекта

Проект загружен в плоской структуре:
- Java-файлы в корне репозитория — исходники Fabric-мода.
- `fabric.mod.json` и `scptycoon.mixins.json` — метаданные Fabric.
- `gen_assets.py` — генератор текстур и моделей.
- `Core.cs`, `MainWindow.cs`, `App.xaml`, `MainWindow.xaml`, `Launcher.csproj` — WPF-лаунчер.
- `build.gradle` — сборка мода; `.github/workflows/build.yml` — CI-сборка.

## Локальная сборка

Нужны JDK 17, Gradle 8.5+, .NET 8 SDK и Python 3.10+.

Запустить `build.bat`. Результат: `dist\SCP-Foundation-Launcher.exe`.
Скрипт сначала собирает Fabric-мод, затем встраивает JAR внутрь лаунчера и публикует self-contained EXE.

## Сборка на GitHub

Откройте **Actions → Build SCP Foundation Tycoon**. После успешного запуска скачайте артефакт
`SCP-Foundation-Tycoon-Windows`. В архиве находятся EXE и SHA-256 контрольная сумма.

## Игра

В лаунчере нажмите «Играть». Первый запуск скачивает Minecraft 1.20.1, Fabric и Java 17.
После входа в новый мир база Фонда создаётся автоматически. Клавиша **K** открывает консоль Директора.
Для тестирования доступны команды `/scp help` и `/scp fullbase`.

## Антивирус

Гарантировать отсутствие ложных срабатываний невозможно. В проекте не используются упаковщики,
автозапуск или запрос прав администратора. Ложное срабатывание можно отправить в Microsoft:
https://www.microsoft.com/wdsi/filesubmission
