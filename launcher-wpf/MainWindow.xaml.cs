using System.Diagnostics;
using System.IO;
using System.Reflection;
using System.Windows;
using System.Windows.Input;

namespace ScpFoundationLauncher;

public partial class MainWindow : Window
{
    private readonly string _gameDir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), ".scp-foundation-tycoon");
    private string _nickname = "Director";

    public MainWindow()
    {
        InitializeComponent();
        Directory.CreateDirectory(_gameDir);
        var settings = Path.Combine(_gameDir, "launcher_config.json");
        if (File.Exists(settings))
        {
            try
            {
                using var doc = System.Text.Json.JsonDocument.Parse(File.ReadAllText(settings));
                if (doc.RootElement.TryGetProperty("nick", out var nick)) _nickname = nick.GetString() ?? _nickname;
            }
            catch { }
        }
        NicknameBox.Text = _nickname;
    }

    private void Window_MouseLeftButtonDown(object sender, MouseButtonEventArgs e)
    {
        if (e.ButtonState == MouseButtonState.Pressed && e.OriginalSource is not System.Windows.Controls.Button) DragMove();
    }
    private void Minimize_Click(object sender, RoutedEventArgs e) => WindowState = WindowState.Minimized;
    private void Maximize_Click(object sender, RoutedEventArgs e) => WindowState = WindowState == WindowState.Maximized ? WindowState.Normal : WindowState.Maximized;
    private void Close_Click(object sender, RoutedEventArgs e) => Close();
    private void Home_Click(object sender, RoutedEventArgs e) { HomePanel.Visibility = Visibility.Visible; OtherPanel.Visibility = Visibility.Collapsed; }
    private void Profile_Click(object sender, RoutedEventArgs e) => ShowOther("ПРОФИЛЬ");
    private void Settings_Click(object sender, RoutedEventArgs e) => ShowOther("НАСТРОЙКИ");
    private void ShowOther(string title) { HomePanel.Visibility = Visibility.Collapsed; OtherPanel.Visibility = Visibility.Visible; PageTitle.Text = title; }
    private void OpenFolder_Click(object sender, RoutedEventArgs e)
    {
        Directory.CreateDirectory(_gameDir);
        Process.Start(new ProcessStartInfo("explorer.exe", _gameDir) { UseShellExecute = true });
    }
    private void Prepare_Click(object sender, RoutedEventArgs e)
    {
        _nickname = string.IsNullOrWhiteSpace(NicknameBox.Text) ? "Director" : NicknameBox.Text.Trim();
        var cfg = System.Text.Json.JsonSerializer.Serialize(new { nick = _nickname, version = "1.20.1", loader = "fabric" }, new System.Text.Json.JsonSerializerOptions { WriteIndented = true });
        File.WriteAllText(Path.Combine(_gameDir, "launcher_config.json"), cfg);
        StatusText.Text = "Профиль сохранён. Следующий этап миграции — перенос установки Minecraft/Fabric, авторизации и запуска из старого Python-лаунчера.";
        MessageBox.Show("WPF-интерфейс создан. Игровое ядро запуска ещё переносится — старый лаунчер пока не удалён.", "SCP Foundation Launcher", MessageBoxButton.OK, MessageBoxImage.Information);
    }
}
