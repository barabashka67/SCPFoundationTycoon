# SCP: Foundation Tycoon v2.2 (Fabric 1.20.1)

## Структура
- `mod/src` — весь код мода, `mod/res` — два json
- `launcher/` — лаунчер (C# WPF)
- `gen_assets.py` — текстуры и модели (запускается при сборке)

## Сборка
`build.bat` (JDK 17, Gradle 8.5, .NET 8 SDK, Python) → `dist\SCP-Foundation-Launcher.exe`.
Или загрузите проект на GitHub → Actions → build → Artifacts.

## Игра
Меню игры → НАЧАТЬ. На поверхности склад с лифтом, под землёй комплекс. K — меню Фонда. `/scp help`, `/scp fullbase` для теста.

## Антивирус
Гарантировать отсутствие срабатываний нельзя. Здесь нет упаковщиков, автозапуска и прав администратора.
Ложное срабатывание можно отправить: https://www.microsoft.com/wdsi/filesubmission
