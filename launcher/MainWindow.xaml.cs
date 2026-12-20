using System.Diagnostics;
using System.IO;
using System.Windows;

namespace SCPFoundationLauncher;

public partial class MainWindow : Window
{
    public MainWindow()
    {
        InitializeComponent();
    }

    private void LaunchButton_Click(object sender, RoutedEventArgs e)
    {
        // The dedicated game bootstrapper will be connected here after
        // Microsoft account authentication and game-file provisioning are implemented.
        var gameDirectory = Path.Combine(
            Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
            "SCPFoundationTycoon", "game");

        Directory.CreateDirectory(gameDirectory);
        StatusText.Text = "Игровая среда подготовлена. Требуется подключить авторизацию и загрузчик Minecraft.";
        LaunchButton.IsEnabled = false;
        LaunchButton.Content = "ПОДГОТОВКА ПРОДОЛЖАЕТСЯ";
    }
}
