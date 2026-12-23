using System.Text.Json;

namespace ScpLauncher.Core;

/// <summary>Настройки лаунчера (хранятся в %APPDATA%\.scp-foundation-tycoon\launcher_config.json).</summary>
public sealed class LauncherConfig
{
    public string Nick { get; set; } = "Director";
    public int Ram { get; set; } = 4;
    public string Res { get; set; } = "1920x1080";
    public string Graphics { get; set; } = "Высокая";
    public string Lang { get; set; } = "Русский";
    public bool Fullscreen { get; set; }
    public int Render { get; set; } = 12;
    public bool Slim { get; set; }
    public int Launches { get; set; }
    public int Seconds { get; set; }
    public string Account { get; set; } = "offline";
    public string MsClientId { get; set; } = "";
    public string MsName { get; set; } = "";
    public string MsUuid { get; set; } = "";
    public string MsRefresh { get; set; } = "";
    public string Accent { get; set; } = "Красный";
    public bool Anim { get; set; } = true;
    public bool Hud { get; set; } = true;
    public string HudCorner { get; set; } = "Слева сверху";
    public int HudScale { get; set; } = 100;
    public int HudOpacity { get; set; } = 60;
    public bool HudAnim { get; set; } = true;
    public bool AutoJoin { get; set; } = false;
    public int MaxFps { get; set; } = 120;
    public bool VSync { get; set; } = true;
    public bool Ao { get; set; } = true;
    public int Sens { get; set; } = 50;

    public static readonly Dictionary<string, string> Accents = new()
    {
        ["Красный"] = "#D93A2C", ["Графит"] = "#AAB0BD", ["Синий"] = "#3B82F6", ["Фиолетовый"] = "#8B5CF6",
    };

    private static readonly JsonSerializerOptions Json = new() { WriteIndented = true, Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping };

    public static string GameDir
    {
        get
        {
            string root = Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData);
            if (string.IsNullOrEmpty(root)) root = Environment.GetFolderPath(Environment.SpecialFolder.UserProfile);
            return Path.Combine(root, ".scp-foundation-tycoon");
        }
    }

    public static string ConfigPath => Path.Combine(GameDir, "launcher_config.json");

    public static LauncherConfig Load()
    {
        try
        {
            if (File.Exists(ConfigPath))
                return JsonSerializer.Deserialize<LauncherConfig>(File.ReadAllText(ConfigPath), Json) ?? new LauncherConfig();
        }
        catch { /* повреждённый файл — берём значения по умолчанию */ }
        return new LauncherConfig();
    }

    public void Save()
    {
        Directory.CreateDirectory(GameDir);
        File.WriteAllText(ConfigPath, JsonSerializer.Serialize(this, Json));
    }

    public string AccentHex => Accents.TryGetValue(Accent, out var h) ? h : "#D93A2C";

    /// <summary>Применяет настройки к options.txt и пишет scp_ui.json для мода.</summary>
    public void WriteGameFiles()
    {
        Directory.CreateDirectory(GameDir);
        string optPath = Path.Combine(GameDir, "options.txt");
        var opts = new Dictionary<string, string>();
        if (File.Exists(optPath))
            foreach (var line in File.ReadAllLines(optPath))
            {
                int i = line.IndexOf(':');
                if (i > 0) opts[line[..i]] = line[(i + 1)..];
            }
        opts["lang"] = Lang == "Русский" ? "ru_ru" : "en_us";
        opts["graphicsMode"] = Graphics switch { "Низкая" => "0", "Ультра" => "2", _ => "1" };
        opts["renderDistance"] = Render.ToString();
        opts["fullscreen"] = Fullscreen ? "true" : "false";
        opts["maxFps"] = Math.Min(MaxFps, 260).ToString();
        opts["enableVsync"] = VSync ? "true" : "false";
        opts["ao"] = Ao ? "true" : "false";
        opts["mouseSensitivity"] = (Sens / 100.0).ToString("0.000", System.Globalization.CultureInfo.InvariantCulture);
        opts["tutorialStep"] = "none";
        opts["onboardAccessibility"] = "false";
        File.WriteAllLines(optPath, opts.Select(kv => kv.Key + ":" + kv.Value));

        string corner = HudCorner switch { "Справа сверху" => "tr", "Слева снизу" => "bl", "Справа снизу" => "br", _ => "tl" };
        var ui = new Dictionary<string, object>
        {
            ["hud"] = Hud, ["hudCorner"] = corner,
            ["hudScale"] = HudScale / 100.0, ["hudOpacity"] = HudOpacity / 100.0,
            ["hudAnim"] = HudAnim, ["accent"] = AccentHex, ["autoJoin"] = AutoJoin,
        };
        File.WriteAllText(Path.Combine(GameDir, "scp_ui.json"), JsonSerializer.Serialize(ui));
        string flag = Path.Combine(GameDir, "scp_skin_slim.flag");
        if (Slim) File.WriteAllText(flag, "slim"); else if (File.Exists(flag)) File.Delete(flag);
    }
}
