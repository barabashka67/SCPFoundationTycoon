using System;
using System.Threading;
using System.Threading.Tasks;
using System.Diagnostics;
using System.IO;
using System.Text.RegularExpressions;
using System.Windows;
using System.Windows.Input;
using System.Windows.Controls;

namespace ScpFoundationLauncher;

public partial class MainWindow : Window
{
    private readonly string _gameDir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), ".scp-foundation-tycoon");
    private string _nickname = "Director";
    private CancellationTokenSource? _launchCts;
    private Process? _gameProcess;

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
                if (doc.RootElement.TryGetProperty("nick", out var nick) || doc.RootElement.TryGetProperty("Nick", out nick))
                    _nickname = nick.GetString() ?? _nickname;
            }
            catch { }
        }
        NicknameBox.Text = _nickname;
        ProfileNick.Text = _nickname;
        RamBox.SelectedIndex = 1;
    }

    private void Window_MouseLeftButtonDown(object sender, MouseButtonEventArgs e)
    {
        if (e.ButtonState == MouseButtonState.Pressed && e.OriginalSource is not Button) DragMove();
    }

    private void Minimize_Click(object sender, RoutedEventArgs e) => WindowState = WindowState.Minimized;
    private void Maximize_Click(object sender, RoutedEventArgs e) => WindowState = WindowState == WindowState.Maximized ? WindowState.Normal : WindowState.Maximized;
    private void Close_Click(object sender, RoutedEventArgs e) => Close();

    private void Home_Click(object sender, RoutedEventArgs e)
    {
        HomePanel.Visibility = Visibility.Visible;
        OtherPanel.Visibility = Visibility.Collapsed;
    }

    private void ShowOther(string title, string info = "", bool profile = false)
    {
        HomePanel.Visibility = Visibility.Collapsed;
        OtherPanel.Visibility = Visibility.Visible;
        PageTitle.Text = title;
        ProfileSettings.Visibility = profile ? Visibility.Visible : Visibility.Collapsed;
        InfoPage.Visibility = profile ? Visibility.Collapsed : Visibility.Visible;
        InfoText.Text = info;
    }

    private void Profile_Click(object sender, RoutedEventArgs e) => ShowOther("ПРОФИЛЬ", profile: true);
    private void Settings_Click(object sender, RoutedEventArgs e) => ShowOther("НАСТРОЙКИ", "Настройки графики, разрешения и языка доступны на главной странице. Параметры профиля и выделение оперативной памяти находятся в разделе «Профиль».");
    private void Skins_Click(object sender, RoutedEventArgs e) => ShowOther("СКИНЫ", "Здесь будет выбор и предпросмотр скина Minecraft. Сейчас используется стандартный офлайн-профиль.");
    private void Models_Click(object sender, RoutedEventArgs e) => ShowOther("МОДЕЛИ", "Каталог моделей SCP относится к игровому моду. Новые модели и анимации будут отображаться здесь после подключения каталога.");
    private void Achievements_Click(object sender, RoutedEventArgs e) => ShowOther("ДОСТИЖЕНИЯ", "Достижения открываются в игровом мире SCP Foundation Tycoon.");
    private void About_Click(object sender, RoutedEventArgs e) => ShowOther("О ПРОЕКТЕ", "SCP Foundation Tycoon — мод-тайкун для Minecraft 1.20.1 на Fabric. Стройте подземный комплекс, исследуйте аномалии и обеспечивайте безопасность Фонда.");

    private void OpenFolder_Click(object sender, RoutedEventArgs e)
    {
        Directory.CreateDirectory(_gameDir);
        Process.Start(new ProcessStartInfo("explorer.exe", _gameDir) { UseShellExecute = true });
    }

    private async void Launch_Click(object sender, RoutedEventArgs e)
    {
        if (_gameProcess is { HasExited: false }) { MessageBox.Show("Minecraft уже запущен."); return; }
        try
        {
            _launchCts = new CancellationTokenSource();
            var cfg = new LauncherConfig
            {
                Nick = string.IsNullOrWhiteSpace(NicknameBox.Text) ? "Director" : NicknameBox.Text.Trim(),
                Ram = int.TryParse((RamBox.SelectedItem as ComboBoxItem)?.Content?.ToString(), out var ram) ? ram * 1024 : 4096,
                Fullscreen = FullscreenBox.IsChecked == true,
                GameDir = _gameDir
            };
            if (!Regex.IsMatch(cfg.Nick, "^[A-Za-z0-9_]{3,16}$"))
                throw new InvalidOperationException("Ник должен содержать от 3 до 16 символов: латинские буквы, цифры и _.");

            _nickname = cfg.Nick;
            ProfileNick.Text = _nickname;
            Directory.CreateDirectory(_gameDir);
            await File.WriteAllTextAsync(Path.Combine(_gameDir, "launcher_config.json"),
                System.Text.Json.JsonSerializer.Serialize(cfg, new System.Text.Json.JsonSerializerOptions { WriteIndented = true }));

            Progress.Value = 0;
            StatusText.Text = "Подготовка к первому запуску…";
            var progress = new Progress<(string Message, int Percent)>(p => { StatusText.Text = p.Message; Progress.Value = p.Percent; });
            var bootstrapper = new MinecraftBootstrapper(_gameDir, progress);
            var version = await bootstrapper.PrepareAsync(_launchCts.Token);
            StatusText.Text = "Запускаю Minecraft…";
            _gameProcess = await bootstrapper.LaunchAsync(cfg, version, _launchCts.Token);
            Progress.Value = 100;
            StatusText.Text = "Minecraft запущен. Окно лаунчера можно свернуть.";
            _gameProcess.EnableRaisingEvents = true;
            _gameProcess.Exited += (_, _) => Dispatcher.Invoke(() =>
            {
                var exitCode = _gameProcess?.ExitCode ?? -1;
                StatusText.Text = exitCode == 0
                    ? "Minecraft закрыт. Журнал: minecraft-launch.log"
                    : $"Minecraft завершился с ошибкой (код {exitCode}). Журнал: {Path.Combine(_gameDir, "minecraft-launch.log")}";
                _gameProcess?.Dispose();
                _gameProcess = null;
            });
        }
        catch (OperationCanceledException) { StatusText.Text = "Запуск отменён."; }
        catch (Exception ex)
        {
            StatusText.Text = "Не удалось запустить игру.";
            MessageBox.Show(ex.Message, "Ошибка запуска SCP Foundation", MessageBoxButton.OK, MessageBoxImage.Error);
        }
        finally { _launchCts?.Dispose(); _launchCts = null; }
    }
}