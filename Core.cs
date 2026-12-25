// Движок лаунчера: настройки, загрузки, установка игры, запуск, моды, вход Microsoft.
using System.IO;
using System.IO.Compression;
using System.Net.Http;
using System.Text.Json;
using System.Net.Http.Headers;
using System.Security.Cryptography;
using System.Text.Json.Nodes;
using System.Diagnostics;
using System.Text;
using System.Net.Http.Json;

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

public sealed record Progress(string Status, double Fraction);

/// <summary>Надёжная загрузка файлов: временный файл, проверка размера/хэша, повторы.</summary>
public static class Dl
{
    public static HttpClient CreateClient()
    {
        var c = new HttpClient { Timeout = TimeSpan.FromMinutes(5) };
        c.DefaultRequestHeaders.UserAgent.Add(new ProductInfoHeaderValue("ScpFoundationLauncher", "2.0"));
        return c;
    }

    public static bool Ok(string path, long size)
    {
        var fi = new FileInfo(path);
        return fi.Exists && fi.Length > 0 && (size <= 0 || fi.Length == size);
    }

    public static async Task FileAsync(HttpClient http, string url, string path, long size, string? sha1, CancellationToken ct)
    {
        if (Ok(path, size))
        {
            if (sha1 == null) return;
            string existingHash = Convert.ToHexString(SHA1.HashData(await File.ReadAllBytesAsync(path, ct))).ToLowerInvariant();
            if (existingHash.Equals(sha1, StringComparison.OrdinalIgnoreCase)) return;
            // Файл может иметь правильный размер, но быть повреждённым. Перекачиваем его.
        }
        Directory.CreateDirectory(Path.GetDirectoryName(path)!);
        Exception? last = null;
        for (int attempt = 0; attempt < 3; attempt++)
        {
            try
            {
                string tmp = path + ".part";
                using (var resp = await http.GetAsync(url, HttpCompletionOption.ResponseHeadersRead, ct))
                {
                    resp.EnsureSuccessStatusCode();
                    await using var src = await resp.Content.ReadAsStreamAsync(ct);
                    await using var dst = File.Create(tmp);
                    await src.CopyToAsync(dst, ct);
                }
                if (sha1 != null)
                {
                    string h = Convert.ToHexString(SHA1.HashData(await File.ReadAllBytesAsync(tmp, ct))).ToLowerInvariant();
                    if (!h.Equals(sha1, StringComparison.OrdinalIgnoreCase)) throw new IOException("Контрольная сумма не совпала: " + url);
                }
                File.Move(tmp, path, true);
                return;
            }
            catch (Exception e) when (e is not OperationCanceledException) { last = e; await Task.Delay(400 * (attempt + 1), ct); }
        }
        throw new IOException("Не удалось скачать " + url + ": " + last?.Message, last);
    }

    /// <summary>Параллельная загрузка с прогрессом.</summary>
    public static async Task ManyAsync(HttpClient http, IReadOnlyList<(string url, string path, long size, string? sha1)> files,
        string status, IProgress<Progress> prog, double from, double to, CancellationToken ct)
    {
        if (files.Count == 0) return;
        int done = 0; var gate = new SemaphoreSlim(12);
        var tasks = files.Select(async f =>
        {
            await gate.WaitAsync(ct);
            try { await FileAsync(http, f.url, f.path, f.size, f.sha1, ct); }
            finally
            {
                gate.Release();
                int n = Interlocked.Increment(ref done);
                prog.Report(new Progress($"{status} ({n}/{files.Count})", from + (to - from) * n / files.Count));
            }
        });
        await Task.WhenAll(tasks);
    }
}

/// <summary>Установка Minecraft 1.20.1 + Fabric + Java от Mojang в изолированную папку.</summary>
public sealed class Installer
{
    public const string McVersion = "1.20.1";
    private const string ManifestUrl = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private const string RuntimeUrl = "https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json";
    private const string AssetsUrl = "https://resources.download.minecraft.net/";

    private readonly string root;
    private readonly HttpClient http;

    public Installer(string root, HttpClient http) { this.root = root; this.http = http; }

    public static string RuntimePlatform()
    {
        if (OperatingSystem.IsWindows())
            return System.Runtime.InteropServices.RuntimeInformation.OSArchitecture switch
            {
                System.Runtime.InteropServices.Architecture.Arm64 => "windows-arm64",
                System.Runtime.InteropServices.Architecture.X86 => "windows-x86",
                _ => "windows-x64",
            };
        if (OperatingSystem.IsMacOS()) return "mac-os";
        return "linux";
    }

    public string VersionJsonPath(string id) => Path.Combine(root, "versions", id, id + ".json");

    public string? FindFabricId()
    {
        string dir = Path.Combine(root, "versions");
        if (!Directory.Exists(dir)) return null;
        return Directory.GetDirectories(dir).Select(Path.GetFileName)
            .Where(n => n != null && n.StartsWith("fabric-loader-") && n.EndsWith("-" + McVersion))
            .OrderByDescending(n => n).FirstOrDefault();
    }

    /// <summary>Гарантирует наличие всего для запуска. Возвращает id версии Fabric и путь к java.</summary>
    public async Task<(string versionId, string javaPath)> EnsureAsync(IProgress<Progress> prog, CancellationToken ct)
    {
        Directory.CreateDirectory(root);

        // 1. Ванильный json
        prog.Report(new Progress("Проверка версии Minecraft…", 0.01));
        string vanillaJson = VersionJsonPath(McVersion);
        JsonNode? vanilla = null;
        if (File.Exists(vanillaJson))
        {
            try { vanilla = JsonNode.Parse(await File.ReadAllTextAsync(vanillaJson, ct)); }
            catch { vanilla = null; }
        }
        if (vanilla == null)
        {
            var manifest = JsonNode.Parse(await http.GetStringAsync(ManifestUrl, ct))!;
            var entry = manifest["versions"]!.AsArray().First(v => v!["id"]!.GetValue<string>() == McVersion)!;
            await Dl.FileAsync(http, entry["url"]!.GetValue<string>(), vanillaJson, 0, entry["sha1"]?.GetValue<string>(), ct);
            vanilla = JsonNode.Parse(await File.ReadAllTextAsync(vanillaJson, ct))
                ?? throw new InvalidDataException("Сервер Mojang вернул некорректный version.json.");
        }

        // 2. Fabric. Повреждённый или неподходящий профиль автоматически переустанавливается.
        string? fabricId = FindFabricId();
        JsonNode? fabric = null;
        if (fabricId != null)
        {
            try
            {
                fabric = JsonNode.Parse(await File.ReadAllTextAsync(VersionJsonPath(fabricId), ct));
                if (fabric?["inheritsFrom"]?.GetValue<string>() != McVersion || fabric["mainClass"] == null)
                    fabric = null;
            }
            catch { fabric = null; }
        }
        if (fabric == null)
        {
            prog.Report(new Progress("Загрузка Fabric…", 0.03));
            var loaders = JsonNode.Parse(await http.GetStringAsync($"https://meta.fabricmc.net/v2/versions/loader/{McVersion}", ct))!.AsArray();
            var pick = loaders.FirstOrDefault(l => l!["loader"]!["stable"]?.GetValue<bool>() == true) ?? loaders.First();
            string lv = pick!["loader"]!["version"]!.GetValue<string>();
            string profile = await http.GetStringAsync($"https://meta.fabricmc.net/v2/versions/loader/{McVersion}/{lv}/profile/json", ct);
            fabricId = $"fabric-loader-{lv}-{McVersion}";
            string profilePath = VersionJsonPath(fabricId);
            Directory.CreateDirectory(Path.GetDirectoryName(profilePath)!);
            string tempProfile = profilePath + ".part";
            await File.WriteAllTextAsync(tempProfile, profile, ct);
            File.Move(tempProfile, profilePath, true);
            fabric = JsonNode.Parse(profile) ?? throw new InvalidDataException("Fabric вернул некорректный профиль запуска.");
        }

        // 3. Клиент
        var client = vanilla["downloads"]!["client"]!;
        await Dl.FileAsync(http, client["url"]!.GetValue<string>(), Path.Combine(root, "versions", McVersion, McVersion + ".jar"),
            client["size"]?.GetValue<long>() ?? 0, client["sha1"]?.GetValue<string>(), ct);

        // 4. Библиотеки
        var libs = new List<(string url, string path, long size, string? sha1)>();
        foreach (var lib in LaunchBuilder.MergedLibraries(vanilla, fabric))
        {
            var d = LaunchBuilder.LibDownload(root, lib);
            if (d != null) libs.Add(d.Value);
        }
        await Dl.ManyAsync(http, libs, "Библиотеки", prog, 0.05, 0.35, ct);

        // 4.1. Нативные библиотеки LWJGL и других компонентов.
        // Без распаковки natives Minecraft завершается при инициализации GLFW/OpenAL.
        var nativeFiles = LaunchBuilder.NativeDownloads(root, vanilla, fabric);
        if (nativeFiles.Count == 0) throw new InvalidDataException("В профиле Minecraft не найдены нативные библиотеки для этой системы.");
        await Dl.ManyAsync(http, nativeFiles, "Нативные библиотеки", prog, 0.35, 0.42, ct);
        LaunchBuilder.ExtractNatives(root, fabricId, nativeFiles.Select(x => x.path));

        // 5. Ресурсы
        var ai = vanilla["assetIndex"]!;
        string idxId = ai["id"]!.GetValue<string>();
        string idxPath = Path.Combine(root, "assets", "indexes", idxId + ".json");
        await Dl.FileAsync(http, ai["url"]!.GetValue<string>(), idxPath, ai["size"]?.GetValue<long>() ?? 0, ai["sha1"]?.GetValue<string>(), ct);
        var objects = JsonNode.Parse(await File.ReadAllTextAsync(idxPath, ct))!["objects"]!.AsObject();
        var assets = new List<(string url, string path, long size, string? sha1)>();
        foreach (var kv in objects)
        {
            string hash = kv.Value!["hash"]!.GetValue<string>(); long size = kv.Value["size"]!.GetValue<long>();
            string sub = hash[..2];
            assets.Add((AssetsUrl + sub + "/" + hash, Path.Combine(root, "assets", "objects", sub, hash), size, hash));
        }
        await Dl.ManyAsync(http, assets, "Ресурсы игры", prog, 0.35, 0.80, ct);

        // 6. Java
        string component = vanilla["javaVersion"]?["component"]?.GetValue<string>() ?? "java-runtime-gamma";
        string java = await EnsureJavaAsync(component, prog, ct);
        prog.Report(new Progress("Готово", 1.0));
        return (fabricId, java);
    }

    private async Task<string> EnsureJavaAsync(string component, IProgress<Progress> prog, CancellationToken ct)
    {
        string platform = RuntimePlatform();
        string home = Path.Combine(root, "runtime", component, platform, component);
        string exe = Path.Combine(home, "bin", OperatingSystem.IsWindows() ? "java.exe" : "java");
        if (File.Exists(exe) && File.Exists(Path.Combine(home, ".installed"))) return exe;

        prog.Report(new Progress("Загрузка Java…", 0.81));
        var all = JsonNode.Parse(await http.GetStringAsync(RuntimeUrl, ct))!;
        var arr = all[platform]?[component]?.AsArray();
        if (arr == null || arr.Count == 0) throw new InvalidOperationException($"Java {component} недоступна для {platform}.");
        string murl = arr[0]!["manifest"]!["url"]!.GetValue<string>();
        var files = JsonNode.Parse(await http.GetStringAsync(murl, ct))!["files"]!.AsObject();
        var todo = new List<(string url, string path, long size, string? sha1)>();
        var exec = new List<string>();
        foreach (var kv in files)
        {
            string target = Path.Combine(home, kv.Key.Replace('/', Path.DirectorySeparatorChar));
            string type = kv.Value!["type"]!.GetValue<string>();
            if (type == "directory") { Directory.CreateDirectory(target); continue; }
            if (type != "file") continue;
            var raw = kv.Value["downloads"]!["raw"]!;
            todo.Add((raw["url"]!.GetValue<string>(), target, raw["size"]?.GetValue<long>() ?? 0, raw["sha1"]?.GetValue<string>()));
            if (kv.Value["executable"]?.GetValue<bool>() == true) exec.Add(target);
        }
        await Dl.ManyAsync(http, todo, "Java", prog, 0.81, 0.99, ct);
        if (!OperatingSystem.IsWindows())
            foreach (var f in exec) File.SetUnixFileMode(f, (UnixFileMode)0b111_101_101);
        await File.WriteAllTextAsync(Path.Combine(home, ".installed"), "ok", ct);
        return exe;
    }
}

public sealed class LaunchOptions
{
    public string Name = "Director", Uuid = "", AccessToken = "0", UserType = "legacy";
    public int RamMb = 4096, Width = 1920, Height = 1080;
}

/// <summary>Сборка командной строки запуска из version.json (Fabric + vanilla).</summary>
public static class LaunchBuilder
{
    public static string OfflineUuid(string name)
    {
        var h = MD5.HashData(Encoding.UTF8.GetBytes("OfflinePlayer:" + name));
        h[6] = (byte)((h[6] & 0x0F) | 0x30); h[8] = (byte)((h[8] & 0x3F) | 0x80);
        string x = Convert.ToHexString(h).ToLowerInvariant();
        return $"{x[..8]}-{x[8..12]}-{x[12..16]}-{x[16..20]}-{x[20..]}";
    }

    // ---------- правила ----------
    public static bool RulesAllow(JsonNode? rules, IDictionary<string, bool> features)
    {
        if (rules is not JsonArray arr || arr.Count == 0) return true;
        bool allowed = false;
        foreach (var r in arr)
        {
            if (r == null) continue;
            bool match = true;
            var os = r["os"];
            if (os != null)
            {
                string? name = os["name"]?.GetValue<string>(), arch = os["arch"]?.GetValue<string>();
                if (name != null && name != (OperatingSystem.IsWindows() ? "windows" : OperatingSystem.IsMacOS() ? "osx" : "linux")) match = false;
                if (arch != null && arch == "x86" && Environment.Is64BitOperatingSystem) match = false;
            }
            if (r["features"] is JsonObject fo)
                foreach (var f in fo)
                {
                    features.TryGetValue(f.Key, out bool have);
                    if (have != (f.Value?.GetValue<bool>() ?? false)) match = false;
                }
            if (match) allowed = r["action"]!.GetValue<string>() == "allow";
        }
        return allowed;
    }

    private static readonly Dictionary<string, bool> NoFeatures = new();

    // ---------- библиотеки ----------
    public static string MavenPath(string name)
    {
        var p = name.Split(':');
        string group = p[0].Replace('.', '/'), art = p[1], ver = p[2];
        string cls = p.Length > 3 ? "-" + p[3] : "";
        string ext = "jar";
        int at = ver.IndexOf('@'); if (at > 0) { ext = ver[(at + 1)..]; ver = ver[..at]; }
        return $"{group}/{art}/{ver}/{art}-{ver}{cls}.{ext}";
    }

    private static string Key(string name)
    {
        var p = name.Split(':');
        return p[0] + ":" + p[1] + (p.Length > 3 ? ":" + p[3] : "");
    }

    public static IEnumerable<JsonNode> MergedLibraries(JsonNode parent, JsonNode child)
    {
        var map = new Dictionary<string, JsonNode>(); var order = new List<string>();
        foreach (var src in new[] { parent, child })
            if (src["libraries"] is JsonArray la)
                foreach (var l in la)
                {
                    if (l == null || !RulesAllow(l["rules"], NoFeatures)) continue;
                    string k = Key(l["name"]!.GetValue<string>());
                    if (!map.ContainsKey(k)) order.Add(k);
                    map[k] = l;
                }
        return order.Select(k => map[k]);
    }

    public static (string url, string path, long size, string? sha1)? LibDownload(string root, JsonNode lib)
    {
        var art = lib["downloads"]?["artifact"];
        if (art != null)
        {
            string rel = art["path"]!.GetValue<string>();
            return (art["url"]!.GetValue<string>(), Path.Combine(root, "libraries", rel.Replace('/', Path.DirectorySeparatorChar)),
                art["size"]?.GetValue<long>() ?? 0, art["sha1"]?.GetValue<string>());
        }
        string name = lib["name"]!.GetValue<string>();
        string baseUrl = lib["url"]?.GetValue<string>() ?? "https://libraries.minecraft.net/";
        if (!baseUrl.EndsWith('/')) baseUrl += "/";
        string path = MavenPath(name);
        return (baseUrl + path, Path.Combine(root, "libraries", path.Replace('/', Path.DirectorySeparatorChar)), 0, null);
    }

    // ---------- нативные библиотеки ----------
    public static List<(string url, string path, long size, string? sha1)> NativeDownloads(string root, JsonNode parent, JsonNode child)
    {
        string os = OperatingSystem.IsWindows() ? "windows" : OperatingSystem.IsMacOS() ? "osx" : "linux";
        string arch = Environment.Is64BitOperatingSystem ? "64" : "32";
        var result = new List<(string url, string path, long size, string? sha1)>();
        foreach (var lib in MergedLibraries(parent, child))
        {
            string? classifier = lib["natives"]?[os]?.GetValue<string>();
            if (string.IsNullOrWhiteSpace(classifier)) continue;
            classifier = classifier.Replace("${arch}", arch);
            var native = lib["downloads"]?["classifiers"]?[classifier];
            if (native == null) continue;
            string rel = native["path"]?.GetValue<string>()
                ?? MavenPath(lib["name"]!.GetValue<string>()).Replace(".jar", "-" + classifier + ".jar");
            result.Add((
                native["url"]!.GetValue<string>(),
                Path.Combine(root, "libraries", rel.Replace('/', Path.DirectorySeparatorChar)),
                native["size"]?.GetValue<long>() ?? 0,
                native["sha1"]?.GetValue<string>()));
        }
        return result;
    }

    public static void ExtractNatives(string root, string versionId, IEnumerable<string> archives)
    {
        string destination = Path.GetFullPath(Path.Combine(root, "natives", versionId));
        if (Directory.Exists(destination)) Directory.Delete(destination, true);
        Directory.CreateDirectory(destination);
        foreach (string archive in archives)
        {
            if (!File.Exists(archive)) throw new FileNotFoundException("Нативная библиотека не загружена.", archive);
            using var zip = ZipFile.OpenRead(archive);
            foreach (var entry in zip.Entries)
            {
                if (string.IsNullOrEmpty(entry.Name) ||
                    entry.FullName.StartsWith("META-INF/", StringComparison.OrdinalIgnoreCase)) continue;
                string target = Path.GetFullPath(Path.Combine(destination, entry.FullName.Replace('/', Path.DirectorySeparatorChar)));
                if (!target.StartsWith(destination + Path.DirectorySeparatorChar, StringComparison.OrdinalIgnoreCase))
                    throw new InvalidDataException("Недопустимый путь в архиве нативной библиотеки.");
                Directory.CreateDirectory(Path.GetDirectoryName(target)!);
                entry.ExtractToFile(target, true);
            }
        }
    }

    // ---------- запуск ----------
    public static ProcessStartInfo Build(string root, string versionId, string javaPath, LaunchOptions o)
    {
        var child = JsonNode.Parse(File.ReadAllText(Path.Combine(root, "versions", versionId, versionId + ".json")))!;
        string parentId = child["inheritsFrom"]?.GetValue<string>() ?? versionId;
        var parent = parentId == versionId ? child : JsonNode.Parse(File.ReadAllText(Path.Combine(root, "versions", parentId, parentId + ".json")))!;

        if (!File.Exists(javaPath)) throw new FileNotFoundException("Не найдена Java для запуска Minecraft.", javaPath);
        string natives = Path.Combine(root, "natives", versionId);
        if (!Directory.Exists(natives) || !Directory.EnumerateFiles(natives, "*", SearchOption.AllDirectories).Any())
            throw new DirectoryNotFoundException("Нативные библиотеки Minecraft не установлены.");
        var cp = new List<string>();
        foreach (var lib in MergedLibraries(parent, child))
        {
            var d = LibDownload(root, lib);
            if (d != null)
            {
                if (!File.Exists(d.Value.path)) throw new FileNotFoundException("Не найдена библиотека Minecraft: " + lib["name"]!.GetValue<string>(), d.Value.path);
                cp.Add(d.Value.path);
            }
        }
        string clientJar = Path.Combine(root, "versions", parentId, parentId + ".jar");
        if (!File.Exists(clientJar)) throw new FileNotFoundException("Не найден клиент Minecraft.", clientJar);
        cp.Add(clientJar);
        string sep = OperatingSystem.IsWindows() ? ";" : ":";

        var vars = new Dictionary<string, string>
        {
            ["auth_player_name"] = o.Name, ["version_name"] = parentId, ["game_directory"] = root,
            ["assets_root"] = Path.Combine(root, "assets"), ["assets_index_name"] = parent["assetIndex"]!["id"]!.GetValue<string>(),
            ["auth_uuid"] = o.Uuid, ["auth_access_token"] = o.AccessToken, ["clientid"] = "", ["auth_xuid"] = "",
            ["user_type"] = o.UserType, ["version_type"] = "release", ["resolution_width"] = o.Width.ToString(),
            ["resolution_height"] = o.Height.ToString(), ["natives_directory"] = natives, ["launcher_name"] = "ScpFoundationLauncher",
            ["launcher_version"] = "2.0", ["classpath"] = string.Join(sep, cp), ["classpath_separator"] = sep,
            ["library_directory"] = Path.Combine(root, "libraries"),
        };
        var features = new Dictionary<string, bool> { ["has_custom_resolution"] = true };

        var psi = new ProcessStartInfo(javaPath)
        {
            WorkingDirectory = root, UseShellExecute = false, CreateNoWindow = true,
            RedirectStandardOutput = true, RedirectStandardError = true,
        };
        psi.ArgumentList.Add($"-Xmx{o.RamMb}M");
        psi.ArgumentList.Add($"-Xms{Math.Max(512, o.RamMb / 2)}M");
        foreach (var a in Args(parent, "jvm", features, vars)) psi.ArgumentList.Add(a);
        if (!ReferenceEquals(parent, child)) foreach (var a in Args(child, "jvm", features, vars)) psi.ArgumentList.Add(a);
        if (!psi.ArgumentList.Any(a => a.StartsWith("-Djava.library.path"))) psi.ArgumentList.Add("-Djava.library.path=" + natives);
        if (!psi.ArgumentList.Contains("-cp") && !psi.ArgumentList.Contains("-classpath")) { psi.ArgumentList.Add("-cp"); psi.ArgumentList.Add(string.Join(sep, cp)); }
        string mainClass = child["mainClass"]?.GetValue<string>() ?? parent["mainClass"]?.GetValue<string>()
            ?? throw new InvalidDataException("В профиле Minecraft отсутствует mainClass.");
        psi.ArgumentList.Add(mainClass);
        foreach (var a in Args(parent, "game", features, vars)) psi.ArgumentList.Add(a);
        if (!ReferenceEquals(parent, child)) foreach (var a in Args(child, "game", features, vars)) psi.ArgumentList.Add(a);
        return psi;
    }

    private static IEnumerable<string> Args(JsonNode ver, string kind, IDictionary<string, bool> features, Dictionary<string, string> vars)
    {
        if (ver["arguments"]?[kind] is not JsonArray arr) yield break;
        foreach (var a in arr)
        {
            if (a == null) continue;
            if (a is JsonValue v) { yield return Subst(v.GetValue<string>(), vars); continue; }
            if (!RulesAllow(a["rules"], features)) continue;
            var val = a["value"];
            if (val is JsonArray va) { foreach (var x in va) yield return Subst(x!.GetValue<string>(), vars); }
            else if (val != null) yield return Subst(val.GetValue<string>(), vars);
        }
    }

    private static string Subst(string s, Dictionary<string, string> vars)
    {
        foreach (var kv in vars) s = s.Replace("${" + kv.Key + "}", kv.Value);
        return s;
    }
}

/// <summary>В папке mods остаются только наш мод и Fabric API.</summary>
public static class ModSync
{
    public static async Task SyncAsync(string gameDir, Stream? bundledMod, string modFileName, HttpClient http, IProgress<Progress> prog, CancellationToken ct)
    {
        string mods = Path.Combine(gameDir, "mods");
        Directory.CreateDirectory(mods);
        if (bundledMod == null) throw new InvalidOperationException("Мод не вшит в лаунчер (нет mod.jar). Пересоберите лаунчер.");

        string? api = Directory.GetFiles(mods, "fabric-api*.jar")
            .FirstOrDefault(p => Path.GetFileName(p).Contains("1.20.1", StringComparison.OrdinalIgnoreCase));
        foreach (var staleApi in Directory.GetFiles(mods, "fabric-api*.jar"))
            if (staleApi != api) File.Delete(staleApi);
        if (api == null)
        {
            prog.Report(new Progress("Загрузка Fabric API…", 0.5));
            string url = "https://api.modrinth.com/v2/project/fabric-api/version?game_versions=%5B%22" + Installer.McVersion + "%22%5D&loaders=%5B%22fabric%22%5D";
            var versions = JsonNode.Parse(await http.GetStringAsync(url, ct))!.AsArray();
            if (versions.Count == 0) throw new InvalidOperationException("Fabric API для " + Installer.McVersion + " не найден.");
            var files = versions[0]!["files"]!.AsArray();
            var f = files.FirstOrDefault(x => x!["primary"]?.GetValue<bool>() == true) ?? files[0]!;
            var data = await http.GetByteArrayAsync(f!["url"]!.GetValue<string>(), ct);
            string want = f["hashes"]!["sha512"]!.GetValue<string>();
            if (!Convert.ToHexString(SHA512.HashData(data)).Equals(want, StringComparison.OrdinalIgnoreCase))
                throw new InvalidOperationException("Контрольная сумма Fabric API не совпала.");
            api = Path.Combine(mods, f["filename"]!.GetValue<string>());
            await File.WriteAllBytesAsync(api, data, ct);
        }
        string modPath = Path.Combine(mods, modFileName);
        foreach (var jar in Directory.GetFiles(mods, "*.jar"))
            if (jar != api && jar != modPath) File.Delete(jar);
        using var ms = new MemoryStream(); await bundledMod.CopyToAsync(ms, ct);
        var bytes = ms.ToArray();
        if (!File.Exists(modPath) || !SHA256.HashData(File.ReadAllBytes(modPath)).SequenceEqual(SHA256.HashData(bytes)))
            await File.WriteAllBytesAsync(modPath, bytes, ct);
    }
}

public sealed record MsAccount(string Name, string Uuid, string AccessToken, string RefreshToken);

/// <summary>Вход Microsoft → Xbox → Minecraft по коду устройства (без паролей в лаунчере).</summary>
public sealed class MicrosoftAuth
{
    private readonly HttpClient http;
    public MicrosoftAuth(HttpClient http) { this.http = http; }

    private const string Scope = "XboxLive.signin offline_access";

    public async Task<MsAccount> LoginAsync(string clientId, Action<string, string> showCode, CancellationToken ct)
    {
        var dc = await PostForm("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode",
            new() { ["client_id"] = clientId, ["scope"] = Scope }, ct);
        string userCode = dc["user_code"]!.GetValue<string>(), uri = dc["verification_uri"]!.GetValue<string>();
        string device = dc["device_code"]!.GetValue<string>();
        int interval = dc["interval"]?.GetValue<int>() ?? 5, expires = dc["expires_in"]?.GetValue<int>() ?? 900;
        showCode(uri, userCode);
        var end = DateTime.UtcNow.AddSeconds(expires);
        while (DateTime.UtcNow < end)
        {
            await Task.Delay(interval * 1000, ct);
            var t = await PostForm("https://login.microsoftonline.com/consumers/oauth2/v2.0/token", new()
            { ["client_id"] = clientId, ["grant_type"] = "urn:ietf:params:oauth:grant-type:device_code", ["device_code"] = device }, ct);
            if (t["access_token"] != null) return await FinishAsync(t["access_token"]!.GetValue<string>(), t["refresh_token"]?.GetValue<string>() ?? "", ct);
            string err = t["error"]?.GetValue<string>() ?? "";
            if (err == "authorization_pending") continue;
            if (err == "slow_down") { interval += 5; continue; }
            throw new InvalidOperationException("Вход отклонён: " + err);
        }
        throw new TimeoutException("Время ожидания входа истекло.");
    }

    public async Task<MsAccount> RefreshAsync(string clientId, string refresh, CancellationToken ct)
    {
        var t = await PostForm("https://login.microsoftonline.com/consumers/oauth2/v2.0/token", new()
        { ["client_id"] = clientId, ["grant_type"] = "refresh_token", ["refresh_token"] = refresh, ["scope"] = Scope }, ct);
        if (t["access_token"] == null) throw new InvalidOperationException("Сессия Microsoft устарела — войдите заново.");
        return await FinishAsync(t["access_token"]!.GetValue<string>(), t["refresh_token"]?.GetValue<string>() ?? refresh, ct);
    }

    private async Task<MsAccount> FinishAsync(string msToken, string refresh, CancellationToken ct)
    {
        var xbl = await PostJson("https://user.auth.xboxlive.com/user/authenticate", new JsonObject
        {
            ["Properties"] = new JsonObject { ["AuthMethod"] = "RPS", ["SiteName"] = "user.auth.xboxlive.com", ["RpsTicket"] = "d=" + msToken },
            ["RelyingParty"] = "http://auth.xboxlive.com", ["TokenType"] = "JWT",
        }, ct);
        string xblToken = xbl["Token"]!.GetValue<string>(), uhs = xbl["DisplayClaims"]!["xui"]![0]!["uhs"]!.GetValue<string>();
        var xsts = await PostJson("https://xsts.auth.xboxlive.com/xsts/authorize", new JsonObject
        {
            ["Properties"] = new JsonObject { ["SandboxId"] = "RETAIL", ["UserTokens"] = new JsonArray(xblToken) },
            ["RelyingParty"] = "rp://api.minecraftservices.com/", ["TokenType"] = "JWT",
        }, ct);
        string xstsToken = xsts["Token"]!.GetValue<string>();
        var mc = await PostJson("https://api.minecraftservices.com/authentication/login_with_xbox",
            new JsonObject { ["identityToken"] = $"XBL3.0 x={uhs};{xstsToken}" }, ct);
        string access = mc["access_token"]!.GetValue<string>();
        var req = new HttpRequestMessage(HttpMethod.Get, "https://api.minecraftservices.com/minecraft/profile");
        req.Headers.Authorization = new("Bearer", access);
        var resp = await http.SendAsync(req, ct);
        if (!resp.IsSuccessStatusCode) throw new InvalidOperationException("На аккаунте нет Minecraft: Java Edition.");
        var prof = JsonNode.Parse(await resp.Content.ReadAsStringAsync(ct))!;
        string id = prof["id"]!.GetValue<string>();
        string uuid = $"{id[..8]}-{id[8..12]}-{id[12..16]}-{id[16..20]}-{id[20..]}";
        return new MsAccount(prof["name"]!.GetValue<string>(), uuid, access, refresh);
    }

    private async Task<JsonNode> PostForm(string url, Dictionary<string, string> form, CancellationToken ct)
    {
        var r = await http.PostAsync(url, new FormUrlEncodedContent(form), ct);
        return JsonNode.Parse(await r.Content.ReadAsStringAsync(ct)) ?? new JsonObject();
    }

    private async Task<JsonNode> PostJson(string url, JsonNode body, CancellationToken ct)
    {
        var r = await http.PostAsync(url, new StringContent(body.ToJsonString(), Encoding.UTF8, "application/json"), ct);
        string txt = await r.Content.ReadAsStringAsync(ct);
        if (!r.IsSuccessStatusCode) throw new InvalidOperationException($"Ошибка авторизации ({(int)r.StatusCode}).");
        return JsonNode.Parse(txt)!;
    }
}
