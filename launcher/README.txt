SCP: Foundation Tycoon — portable launcher
==============================================

1. Распакуйте всю папку SCP-Foundation-Launcher.
2. Не перемещайте SCP-Foundation-Launcher.exe отдельно от папки _internal.
3. Запустите SCP-Foundation-Launcher.exe.
4. Лаунчер установит необходимые компоненты Minecraft/Fabric и запустит встроенный мод.

Проверка целостности:
SHA256SUMS.txt содержит SHA-256 каждого файла сборки. Для проверки в Windows PowerShell:
  Get-FileHash .\SCP-Foundation-Launcher.exe -Algorithm SHA256

Важно:
- Скачивайте сборку только из GitHub Actions проекта barabashka67/SCPFoundationTycoon.
- Не отключайте Microsoft Defender ради запуска.
- Отсутствие цифровой подписи означает, что Windows может показывать предупреждение о неизвестном издателе.
- SHA-256 подтверждает целостность относительно опубликованного списка хешей, но не является антивирусной проверкой.
