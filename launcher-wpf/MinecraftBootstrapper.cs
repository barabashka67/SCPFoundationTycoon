using System;
using System.IO;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using System.Collections.Generic;
using System.Diagnostics;
using System.Net.Http;
using System.IO.Compression;
using System.Security.Cryptography;
using System.Text.Json;
using System.Text.RegularExpressions;

namespace ScpFoundationLauncher;

public sealed class LauncherConfig
{
    public string Nick { get; set; } = "Director";
    public int Ram { get; set; } = 4096;
    public int Width { get; set; } = 1280;
    public int Height { get; set; } = 720;
    public bool Fullscreen { get; set; }
    public string GameDir { get; set; } = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), ".scp-foundation-tycoon");
}

public sealed class MinecraftBootstrapper
{
    public const string McVersion = "1.20.1";
    private const string FabricLoader = "0.15.11";
    private static readonly HttpClient Http = new() { Timeout = TimeSpan.FromMinutes(5) };
    private readonly string _root;
    private readonly IProgress<(string Message, int Percent)>? _progress;
    public MinecraftBootstrapper(string root, IProgress<(string Message, int Percent)>? progress = null) { _root = Path.GetFullPath(root); _progress = progress; }
    private void Report(string message, int percent) => _progress?.Report((message, Math.Clamp(percent, 0, 100)));

    public async Task<string> PrepareAsync(CancellationToken ct)
    {
        Directory.CreateDirectory(_root);
        var versions = Path.Combine(_root, "versions");
        var vanillaDir = Path.Combine(versions, McVersion);
        var vanillaJsonPath = Path.Combine(vanillaDir, McVersion + ".json");
        Report("Получение официальных метаданных Minecraft…", 2);
        using var manifest = JsonDocument.Parse(await Http.GetStringAsync("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json", ct));
        var versionEntry = manifest.RootElement.GetProperty("versions").EnumerateArray().First(x => x.GetProperty("id").GetString() == McVersion);
        await DownloadVerifiedAsync(versionEntry.GetProperty("url").GetString()!, vanillaJsonPath, versionEntry.TryGetProperty("sha1", out var sha) ? sha.GetString() : null, ct);
        using var vanillaDoc = JsonDocument.Parse(await File.ReadAllTextAsync(vanillaJsonPath, ct));
        var client = vanillaDoc.RootElement.GetProperty("downloads").GetProperty("client");
        var clientPath = Path.Combine(vanillaDir, McVersion + ".jar");
        Report("Загрузка Minecraft 1.20.1…", 8);
        await DownloadVerifiedAsync(client.GetProperty("url").GetString()!, clientPath, client.GetProperty("sha1").GetString(), ct);

        var fabricId = $"fabric-loader-{FabricLoader}-{McVersion}";
        var fabricDir = Path.Combine(versions, fabricId);
        var fabricJson = Path.Combine(fabricDir, fabricId + ".json");
        if (!File.Exists(fabricJson))
        {
            Report("Установка Fabric Loader…", 15);
            var metaUrl = $"https://meta.fabricmc.net/v2/versions/loader/{McVersion}/{FabricLoader}/profile/json";
            using var response = await Http.GetAsync(metaUrl, ct);
            response.EnsureSuccessStatusCode();
            using var doc = JsonDocument.Parse(await response.Content.ReadAsStringAsync(ct));
            if (doc.RootElement.GetProperty("id").GetString() != fabricId) throw new InvalidDataException("Fabric вернул неожиданный ID профиля.");
            Directory.CreateDirectory(fabricDir);
            await File.WriteAllTextAsync(fabricJson, doc.RootElement.GetRawText(), ct);
        }
        using var fabricDoc = JsonDocument.Parse(await File.ReadAllTextAsync(fabricJson, ct));
        Report("Загрузка библиотек и ресурсов…", 22);
        await EnsureLibrariesAsync(vanillaDoc.RootElement, ct, 22, 42);
        await EnsureLibrariesAsync(fabricDoc.RootElement, ct, 42, 54);
        await EnsureNativesAsync(vanillaDoc.RootElement, ct);
        await EnsureNativesAsync(fabricDoc.RootElement, ct);
        await EnsureAssetsAsync(vanillaDoc.RootElement, ct);
        await EnsureJavaAsync(ct);
        await InstallBundledModAsync(ct);
        Report("Проверка файлов завершена.", 100);
        return fabricId;
    }

    private async Task EnsureLibrariesAsync(JsonElement metadata, CancellationToken ct, int start, int end)
    {
        if (!metadata.TryGetProperty("libraries", out var libs) || libs.ValueKind != JsonValueKind.Array) return;
        var items = libs.EnumerateArray().ToArray();
        var semaphore = new SemaphoreSlim(6);
        int done = 0;
        var tasks = items.Select(async lib =>
        {
            var downloads = lib.TryGetProperty("downloads", out var d) ? d : default;
            if (downloads.ValueKind == JsonValueKind.Object && downloads.TryGetProperty("artifact", out var artifact))
            {
                var rel = artifact.GetProperty("path").GetString()!;
                var dest = SafePath(Path.Combine(_root, "libraries"), rel);
                await semaphore.WaitAsync(ct);
                try { await DownloadVerifiedAsync(artifact.GetProperty("url").GetString()!, dest, artifact.TryGetProperty("sha1", out var h) ? h.GetString() : null, ct); }
                finally { semaphore.Release(); }
            }
            var current = Interlocked.Increment(ref done);
            Report("Библиотеки Minecraft/Fabric…", start + (int)((end - start) * (double)current / Math.Max(1, items.Length)));
        });
        await Task.WhenAll(tasks);
    }

    private async Task EnsureNativesAsync(JsonElement metadata, CancellationToken ct)
    {
        if (!metadata.TryGetProperty("libraries", out var libs)) return;
        var nativesDir = Path.Combine(_root, "natives");
        Directory.CreateDirectory(nativesDir);
        foreach (var lib in libs.EnumerateArray())
        {
            if (!IsAllowed(lib) || !lib.TryGetProperty("downloads", out var downloads) ||
                !downloads.TryGetProperty("classifiers", out var classifiers) ||
                !lib.TryGetProperty("natives", out var natives) || !natives.TryGetProperty("windows", out var nativeName)) continue;
            var classifierName = nativeName.GetString()!.Replace("${arch}", "64", StringComparison.Ordinal);
            if (!classifiers.TryGetProperty(classifierName, out var native)) continue;
            var rel = native.GetProperty("path").GetString()!;
            var archive = SafePath(Path.Combine(_root, "libraries"), rel);
            await DownloadVerifiedAsync(native.GetProperty("url").GetString()!, archive,
                native.TryGetProperty("sha1", out var hash) ? hash.GetString() : null, ct);
            using var zip = ZipFile.OpenRead(archive);
            foreach (var entry in zip.Entries)
            {
                if (string.IsNullOrEmpty(entry.Name) || entry.FullName.StartsWith("META-INF/", StringComparison.OrdinalIgnoreCase)) continue;
                var dest = SafePath(nativesDir, entry.FullName);
                entry.ExtractToFile(dest, true);
            }
        }
    }

    private async Task EnsureAssetsAsync(JsonElement metadata, CancellationToken ct)
    {
        var idx = metadata.GetProperty("assetIndex");
        var id = idx.GetProperty("id").GetString()!;
        var indexPath = Path.Combine(_root, "assets", "indexes", id + ".json");
        await DownloadVerifiedAsync(idx.GetProperty("url").GetString()!, indexPath, idx.TryGetProperty("sha1", out var h) ? h.GetString() : null, ct);
        using var index = JsonDocument.Parse(await File.ReadAllTextAsync(indexPath, ct));
        var objects = index.RootElement.GetProperty("objects").EnumerateObject().ToArray();
        int done = 0;
        using var semaphore = new SemaphoreSlim(8);
        var tasks = objects.Select(async pair =>
        {
            var hash = pair.Value.GetProperty("hash").GetString()!;
            var dest = Path.Combine(_root, "assets", "objects", hash[..2], hash);
            await semaphore.WaitAsync(ct);
            try { await DownloadVerifiedAsync($"https://resources.download.minecraft.net/{hash[..2]}/{hash}", dest, hash, ct); }
            finally { semaphore.Release(); }
            var n = Interlocked.Increment(ref done);
            if (n % 50 == 0 || n == objects.Length) Report($"Ресурсы игры: {n}/{objects.Length}", 55 + (int)(27d * n / objects.Length));
        });
        await Task.WhenAll(tasks);
    }

    private async Task EnsureJavaAsync(CancellationToken ct)
    {
        var java = Path.Combine(_root, "runtime", "java-17", "bin", "javaw.exe");
        if (File.Exists(java)) return;
        Report("Установка встроенной Java 17…", 84);
        var archive = Path.Combine(_root, "runtime", "temurin17.zip");
        Directory.CreateDirectory(Path.GetDirectoryName(archive)!);
        await DownloadVerifiedAsync("https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jre/hotspot/normal/eclipse", archive, null, ct);
        var staging = archive + ".extract";
        if (Directory.Exists(staging)) Directory.Delete(staging, true);
        ZipFile.ExtractToDirectory(archive, staging);
        var inner = Directory.GetDirectories(staging).FirstOrDefault() ?? staging;
        var runtime = Path.Combine(_root, "runtime", "java-17");
        if (Directory.Exists(runtime)) Directory.Delete(runtime, true);
        Directory.Move(inner, runtime);
        if (!File.Exists(java)) throw new InvalidDataException("Архив Java 17 не содержит bin/javaw.exe.");
        try { Directory.Delete(staging, true); File.Delete(archive); } catch { }
    }

    private async Task InstallBundledModAsync(CancellationToken ct)
    {
        Report("Установка встроенного SCP-мода и Fabric API…", 92);
        var mods = Path.Combine(_root, "mods");
        Directory.CreateDirectory(mods);
        var assembly = System.Reflection.Assembly.GetExecutingAssembly();
        await using var stream = assembly.GetManifestResourceStream("scp-foundation-tycoon.jar")
            ?? throw new FileNotFoundException("Встроенный SCP-мод отсутствует в сборке лаунчера.");
        var target = Path.Combine(mods, "scp-foundation-tycoon.jar");
        await using (var output = File.Create(target)) await stream.CopyToAsync(output, ct);
        var apiInfoUrl = "https://api.modrinth.com/v2/project/fabric-api/version?game_versions=%5B%221.20.1%22%5D&loaders=%5B%22fabric%22%5D";
        using var apiDoc = JsonDocument.Parse(await Http.GetStringAsync(apiInfoUrl, ct));
        var apiVersion = apiDoc.RootElement.EnumerateArray().First();
        var file = apiVersion.GetProperty("files").EnumerateArray().FirstOrDefault(f => f.TryGetProperty("primary", out var p) && p.GetBoolean());
        if (file.ValueKind == JsonValueKind.Undefined) file = apiVersion.GetProperty("files")[0];
        var filename = file.GetProperty("filename").GetString()!;
        var url = file.GetProperty("url").GetString()!;
        var expected = file.GetProperty("hashes").GetProperty("sha512").GetString();
        await DownloadVerifiedAsync(url, Path.Combine(mods, filename), expected, ct, true);
        foreach (var old in Directory.GetFiles(mods, "*.jar"))
            if (!Path.GetFileName(old).StartsWith("scp-foundation-tycoon", StringComparison.OrdinalIgnoreCase) && !Path.GetFileName(old).StartsWith("fabric-api", StringComparison.OrdinalIgnoreCase))
                File.Delete(old);
    }

    public async Task<Process> LaunchAsync(LauncherConfig cfg, string versionId, CancellationToken ct)
    {
        var versionJson = Path.Combine(_root, "versions", versionId, versionId + ".json");
        using var fabricDoc = JsonDocument.Parse(await File.ReadAllTextAsync(versionJson, ct));
        var vanillaJson = Path.Combine(_root, "versions", McVersion, McVersion + ".json");
        using var vanillaDoc = JsonDocument.Parse(await File.ReadAllTextAsync(vanillaJson, ct));
        var meta = fabricDoc.RootElement;
        var java = Path.Combine(_root, "runtime", "java-17", "bin", "java.exe");
        if (!File.Exists(java)) throw new FileNotFoundException("Не найдена встроенная Java 17: " + java);
        var cp = new List<string>();
        AddClasspath(vanillaDoc.RootElement, cp);
        AddClasspath(meta, cp);
        cp.Add(Path.Combine(_root, "versions", McVersion, McVersion + ".jar"));
        var mainClass = meta.GetProperty("mainClass").GetString()!;
        var assetsId = vanillaDoc.RootElement.GetProperty("assetIndex").GetProperty("id").GetString()!;
        // LauncherConfig.Ram is stored in megabytes (e.g. 4096), not gigabytes.
        var ramMb = Math.Clamp(cfg.Ram, 2048, 16384);
        var args = new List<string> { "-Xms1G", $"-Xmx{ramMb}M", "-Dfile.encoding=UTF-8", "-Djava.library.path=" + Path.Combine(_root, "natives"), "-cp", string.Join(Path.PathSeparator, cp), mainClass };
        args.Add("--username"); args.Add(SafeName(cfg.Nick));
        args.Add("--version"); args.Add(versionId);
        args.Add("--gameDir"); args.Add(_root);
        args.Add("--assetsDir"); args.Add(Path.Combine(_root, "assets"));
        args.Add("--assetIndex"); args.Add(assetsId);
        args.Add("--uuid"); args.Add(OfflineUuid(cfg.Nick));
        args.Add("--accessToken"); args.Add("0");
        args.Add("--userType"); args.Add("legacy");
        args.Add("--versionType"); args.Add("SCP Foundation Launcher");
        args.Add("--userProperties"); args.Add("{}");
        args.Add("--clientId"); args.Add("00000000-0000-0000-0000-000000000000");
        args.Add("--xuid"); args.Add("0");
        if (cfg.Fullscreen) args.Add("--fullscreen");
        args.Add("--width"); args.Add(cfg.Width.ToString());
        args.Add("--height"); args.Add(cfg.Height.ToString());
        var logPath = Path.Combine(_root, "minecraft-launch.log");
        await File.AppendAllTextAsync(logPath, $"\n===== Запуск {DateTimeOffset.Now:yyyy-MM-dd HH:mm:ss zzz} =====\nJava: {java}\nПрофиль: {cfg.Nick}\nПамять: {ramMb} MB\nВерсия: {versionId}\n", ct);
        var start = new ProcessStartInfo(java)
        {
            WorkingDirectory = _root,
            UseShellExecute = false,
            CreateNoWindow = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            StandardOutputEncoding = System.Text.Encoding.UTF8,
            StandardErrorEncoding = System.Text.Encoding.UTF8
        };
        foreach (var arg in args) start.ArgumentList.Add(arg);
        var process = new Process { StartInfo = start, EnableRaisingEvents = true };
        var logLock = new object();
        void WriteLog(string? line)
        {
            if (line is null) return;
            lock (logLock) File.AppendAllText(logPath, $"[{DateTimeOffset.Now:HH:mm:ss}] {line}{Environment.NewLine}");
        }
        process.OutputDataReceived += (_, e) => WriteLog(e.Data);
        process.ErrorDataReceived += (_, e) => WriteLog(e.Data is null ? null : "[stderr] " + e.Data);
        if (!process.Start()) throw new InvalidOperationException("Не удалось запустить Java.");
        process.BeginOutputReadLine();
        process.BeginErrorReadLine();
        return process;
    }

    private void AddClasspath(JsonElement metadata, List<string> cp)
    {
        if (!metadata.TryGetProperty("libraries", out var libs)) return;
        foreach (var lib in libs.EnumerateArray())
        {
            if (!IsAllowed(lib)) continue;
            if (lib.TryGetProperty("downloads", out var d) && d.TryGetProperty("artifact", out var a))
            {
                var path = a.GetProperty("path").GetString()!;
                var full = SafePath(Path.Combine(_root, "libraries"), path);
                if (File.Exists(full) && !cp.Contains(full, StringComparer.OrdinalIgnoreCase)) cp.Add(full);
            }
            else if (lib.TryGetProperty("name", out var name))
            {
                var parts = name.GetString()!.Split(':');
                if (parts.Length >= 3)
                {
                    var rel = string.Join('/', parts[0].Split('.')) + "/" + parts[1] + "/" + parts[2] + "/" + parts[1] + "-" + parts[2] + ".jar";
                    var full = Path.Combine(_root, "libraries", rel);
                    if (File.Exists(full) && !cp.Contains(full, StringComparer.OrdinalIgnoreCase)) cp.Add(full);
                }
            }
        }
    }

    private static bool IsAllowed(JsonElement lib)
    {
        if (!lib.TryGetProperty("rules", out var rules)) return true;
        bool allowed = false;
        foreach (var rule in rules.EnumerateArray())
        {
            if (rule.TryGetProperty("os", out var os))
            {
                if (os.TryGetProperty("name", out var name) && name.GetString() != "windows") continue;
                if (os.TryGetProperty("arch", out var arch) && arch.GetString() is { } archName)
                {
                    var currentArch = System.Runtime.InteropServices.RuntimeInformation.ProcessArchitecture switch
                    {
                        System.Runtime.InteropServices.Architecture.X64 => "x86_64",
                        System.Runtime.InteropServices.Architecture.X86 => "x86",
                        System.Runtime.InteropServices.Architecture.Arm64 => "aarch64",
                        _ => "unknown"
                    };
                    if (!currentArch.Equals(archName, StringComparison.OrdinalIgnoreCase)) continue;
                }
            }
            var action = rule.GetProperty("action").GetString();
            allowed = action == "allow";
        }
        return allowed;
    }

    private static string SafePath(string root, string relative)
    {
        var fullRoot = Path.GetFullPath(root) + Path.DirectorySeparatorChar;
        var full = Path.GetFullPath(Path.Combine(root, relative.Replace('/', Path.DirectorySeparatorChar)));
        if (!full.StartsWith(fullRoot, StringComparison.OrdinalIgnoreCase)) throw new InvalidDataException("Недопустимый путь файла в метаданных.");
        Directory.CreateDirectory(Path.GetDirectoryName(full)!);
        return full;
    }

    private static async Task DownloadVerifiedAsync(string url, string dest, string? hash, CancellationToken ct, bool sha512 = false)
    {
        Directory.CreateDirectory(Path.GetDirectoryName(dest)!);
        if (File.Exists(dest) && new FileInfo(dest).Length > 0 && string.IsNullOrWhiteSpace(hash)) return;
        if (File.Exists(dest) && !string.IsNullOrWhiteSpace(hash))
        {
            var current = await HashFileAsync(dest, sha512, ct);
            if (current.Equals(hash, StringComparison.OrdinalIgnoreCase)) return;
        }
        using var response = await Http.GetAsync(url, HttpCompletionOption.ResponseHeadersRead, ct);
        response.EnsureSuccessStatusCode();
        var temp = dest + ".download";
        await using (var source = await response.Content.ReadAsStreamAsync(ct))
        await using (var output = File.Create(temp)) await source.CopyToAsync(output, ct);
        if (!string.IsNullOrWhiteSpace(hash))
        {
            var actual = await HashFileAsync(temp, sha512, ct);
            if (!actual.Equals(hash, StringComparison.OrdinalIgnoreCase)) { File.Delete(temp); throw new InvalidDataException("Контрольная сумма не совпала: " + Path.GetFileName(dest)); }
        }
        File.Move(temp, dest, true);
    }

    private static async Task<string> HashFileAsync(string file, bool sha512, CancellationToken ct)
    {
        await using var stream = File.OpenRead(file);
        var hash = sha512 ? await SHA512.HashDataAsync(stream, ct) : await SHA1.HashDataAsync(stream, ct);
        return Convert.ToHexString(hash).ToLowerInvariant();
    }

    private static string SafeName(string name) => Regex.Replace(string.IsNullOrWhiteSpace(name) ? "Director" : name.Trim(), "[^A-Za-z0-9_]", "") is { Length: > 0 } s ? s[..Math.Min(16, s.Length)] : "Director";
    private static string OfflineUuid(string name)
    {
        var bytes = MD5.HashData(System.Text.Encoding.UTF8.GetBytes("OfflinePlayer:" + SafeName(name)));
        bytes[6] = (byte)((bytes[6] & 0x0f) | 0x30); bytes[8] = (byte)((bytes[8] & 0x3f) | 0x80);
        return Convert.ToHexString(bytes).ToLowerInvariant();
    }
}
