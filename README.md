# SCP: Foundation Tycoon — Underground Protocol

Minecraft Java **1.20.1** · Fabric · Java 17

## Концепция обновления
Фонд больше не выглядит как обычная база на поверхности. Основной комплекс расположен под землёй: защищённые уровни, изолированные сектора, технические коридоры и подземные камеры. На поверхности остаются только легендированный периметр, КПП, наблюдательные вышки и замаскированный входной узел.

## Что входит
- Подземное размещение комплекса с сохранением естественного ландшафта над ним.
- Наземный контур охраны: ограждение, прожекторы, КПП и наблюдательные позиции.
- Сеть внутренних проходов между центральным узлом и секторами.
- Сектора Класса-D, исследований, содержания, охраны, МОГ, электростанции и медблок.
- Система экономики, персонала, исследований, доверия Совета О5 и содержания аномалий.
- Доставка объектов и Класса-D вертолётом, группы охраны и сопровождения.
- Дикие аномалии, маяк захвата, камеры и механика прорывов.
- Реакция SCP на игроков: наблюдение, сближение, преследование опасных объектов; SCP-096 реагирует на прямой взгляд.
- Настройки интерфейса и консоль Директора на клавишу K.

## Установка и запуск
1. Установите Minecraft Java 1.20.1 и Fabric Loader.
2. Поместите собранный scp-foundation-tycoon JAR и Fabric API в папку .minecraft/mods.
3. Запустите мир. При первом входе Фонд создаётся автоматически рядом со спавном.

## Сборка
Требуются JDK 17 и Gradle 8.5+.
- Windows: build_all.bat
- Linux/macOS: ./build_all.sh
- Только мод: cd mod && gradle build

GitHub Actions автоматически собирает мод и лаунчер после push в main. Готовый артефакт находится во вкладке Actions → build → Artifacts.

## Тестовые команды
/scp help — список команд. Команды предназначены для тестирования и отладки, а не для обычного прохождения.

## Construction and Class-D residential block
Sector orders now start a saved, staged construction event: a three-person engineering crew fences off the work zone, raises temporary scaffolding, and completes the building over four visible phases. The sector becomes operational only after handover. The expanded underground Class-D block includes separated sleeping wings, dining, showers, a medical point, surveillance and a supervised exercise yard.
