using Microsoft.Win32;
using System.Diagnostics;
using System.IO;
using System.Windows;
using System.Windows.Controls;

namespace SCPFoundationLauncher;

public partial class MainWindow : Window
{
    private readonly string root = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "SCPFoundationTycoon");
    private string? selectedSkin;

    public MainWindow()
    {
        InitializeComponent();
        Directory.CreateDirectory(Path.Combine(root, "skins"));
        Directory.CreateDirectory(Path.Combine(root, "game"));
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
        if (sender is Button button && button.Parent is StackPanel)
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

    private void LaunchButton_Click(object sender, RoutedEventArgs e)
    {
        Directory.CreateDirectory(Path.Combine(root, "game"));
        StatusText.Text = "Папка игрового профиля готова. Реальный запуск Minecraft ожидает интеграции Microsoft OAuth и загрузчика Fabric.";
        MessageBox.Show(this, "Лаунчер пока не запускает Minecraft: сначала необходимо подключить официальный вход Microsoft и загрузку игровых файлов. Скин и настройки профиля уже сохраняются локально.", "Подготовка сборки", MessageBoxButton.OK, MessageBoxImage.Information);
    }
}