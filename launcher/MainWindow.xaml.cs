using Microsoft.Win32;
using System.Diagnostics;
using System.IO;
using System.Net.Http;
using System.Reflection;
using System.Windows;
using System.Windows.Controls;

namespace SCPFoundationLauncher;

public partial class MainWindow : Window
{
    private readonly string root = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "SCPFoundationTycoon");
    private static readonly HttpClient Http = new() { Timeout = TimeSpan.FromMinutes(3) };
    private const string FabricApiUrl = "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.116.0+1.21.1/fabric-api-0.116.0+1.21.1.jar";
    private const string EmbeddedModResource = "SCPFoundationLauncher.Assets.scp-foundation-tycoon.jar";
    private string? selectedSkin;

    public MainWindow()
    {
        InitializeComponent();
        Directory.CreateDirectory(Path.Combine(root, "skins"));
        Directory.CreateDirectory(Path.Combine(root, "game", "mods"));
        LoadProfile();
    }

    private void LoadProfile()
    {
        var config = Path.Combine(root, "profile.txt");
        if (File.Exists(config))
        {
            var lines = File.ReadAllLines(config);
            if (lines.Length > 0 && !string.IsNullOrWhiteSpace(lines[0])) PlayerNameText.Text = lines[0];
            if (lines.Length > 1 && File.Exists(lines[1])) { selectedSkin = lines[1]; SkinFileText.Text = Path.GetFileName(selectedSkin); }
        }
    }

    private void SaveProfile()
    {
        File.WriteAllLines(Path.Combine(root, "profile.txt"), new[] { PlayerNameText.Text, selectedSkin ?? string.Empty });
    }

    private void ChooseSkin_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFileDialog { Title = "Выберите скин Minecraft", Filter = "PNG skin (*.png)|*.png", CheckFileExists = true };
        if (dialog.ShowDialog(this) != true) return;
        try
        {
            var destination = Path.Combine(root, "skins", "player-skin.png");
            File.Copy(dialog.FileName, destination, true);
            selectedSkin = destination;
            SkinFileText.Text = Path.GetFileName(dialog.FileName) + " — сохранён в профиле лаунчера";
            SaveProfile();
            MessageBox.Show(this, "PNG-файл сохранён. Применение скина к игровому аккаунту будет подключено вместе с официальной авторизацией Minecraft.", "Скин сохранён", MessageBoxButton.OK, MessageBoxImage.Information);
        }
        catch (Exception ex)
        {
            MessageBox.Show(this, "Не удалось сохранить скин: " + ex.Message, "Ошибка", MessageBoxButton.OK, MessageBoxImage.Error);
        }
    }

    private void OpenSkinsFolder_Click(object sender, RoutedEventArgs e) => OpenFolder(Path.Combine(root, "skins"));
    private void OpenGameFolder_Click(object sender, RoutedEventArgs e) => OpenFolder(Path.Combine(root, "game"));
    private void OpenSkinsTab_Click(object sender, RoutedEventArgs e)
    {
        if (sender is Button button)
        {
            var tabs = FindVisualParent<TabControl>(button);
            if (tabs != null) tabs.SelectedIndex = 1;
        }
    }

    private static T? FindVisualParent<T>(DependencyObject child) where T : DependencyObject
    {
        var parent = System.Windows.Media.VisualTreeHelper.GetParent(child);
        while (parent != null)
        {
            if (parent is T typed) return typed;
            parent = System.Windows.Media.VisualTreeHelper.GetParent(parent);
        }
        return null;
    }

    private static void OpenFolder(string path)
    {
        Directory.CreateDirectory(path);
        Process.Start(new ProcessStartInfo("explorer.exe", path) { UseShellExecute = true });
    }

    private async void LaunchButton_Click(object sender, RoutedEventArgs e)
    {
        LaunchButton.IsEnabled = false;
        try
        {
            var mods = Path.Combine(root, "game", "mods");
            Directory.CreateDirectory(mods);

            StatusText.Text = "Встраиваем SCP Foundation Tycoon из ресурсов лаунчера...";
            await InstallEmbeddedModAsync(Path.Combine(mods, "scp-foundation-tycoon.jar"));

            StatusText.Text = "Загрузка Fabric API для Minecraft 1.21.1...";
            await DownloadJarAsync(FabricApiUrl, Path.Combine(mods, "fabric-api-0.116.0+1.21.1.jar"));

            StatusText.Text = "Игровые моды подготовлены.";
            MessageBox.Show(this,
                "Готово: SCP Foundation Tycoon уже встроен в этот EXE и извлечён в игровой профиль автоматически. Отдельно скачивать JAR мода не требуется. Fabric API загружен отдельно как зависимость Fabric.\n\nЭто пока подготовка файлов, а не запуск Minecraft: следующий этап — официальный вход Microsoft, установка Minecraft/Fabric и реальный запуск игры.",
                "Профиль подготовлен", MessageBoxButton.OK, MessageBoxImage.Information);
        }
        catch (Exception ex)
        {
            StatusText.Text = "Не удалось подготовить игровой профиль.";
            MessageBox.Show(this, "Ошибка подготовки игровых файлов: " + ex.Message, "Ошибка установки", MessageBoxButton.OK, MessageBoxImage.Error);
        }
        finally
        {
            LaunchButton.IsEnabled = true;
        }
    }

    private static async Task InstallEmbeddedModAsync(string destination)
    {
        await using var resource = Assembly.GetExecutingAssembly().GetManifestResourceStream(EmbeddedModResource)
            ?? throw new InvalidOperationException("В лаунчере не найден встроенный файл мода. Проверьте комплект сборки.");
        await using var output = new FileStream(destination + ".tmp", FileMode.Create, FileAccess.Write, FileShare.None);
        await resource.CopyToAsync(output);
        await output.FlushAsync();
        output.Close();
        File.Move(destination + ".tmp", destination, true);
    }

    private static async Task DownloadJarAsync(string url, string destination)
    {
        using var response = await Http.GetAsync(url, HttpCompletionOption.ResponseHeadersRead);
        response.EnsureSuccessStatusCode();
        var bytes = await response.Content.ReadAsByteArrayAsync();
        if (bytes.Length < 1024 || bytes[0] != 0x50 || bytes[1] != 0x4B)
            throw new InvalidDataException("Сервер вернул файл, который не похож на JAR-архив.");
        var temporary = destination + ".download";
        await File.WriteAllBytesAsync(temporary, bytes);
        File.Move(temporary, destination, true);
    }
}
