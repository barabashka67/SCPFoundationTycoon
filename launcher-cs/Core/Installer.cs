using System.IO.Compression;
using System.Text.Json.Nodes;

namespace ScpLauncher.Core;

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
        if (!File.Exists(vanillaJson))
        {
            var manifest = JsonNode.Parse(await http.GetStringAsync(ManifestUrl, ct))!;
            var entry = manifest["versions"]!.AsArray().First(v => v!["id"]!.GetValue<string>() == McVersion)!;
            await Dl.FileAsync(http, entry["url"]!.GetValue<string>(), vanillaJson, 0, entry["sha1"]?.GetValue<string>(), ct);
        }
        var vanilla = JsonNode.Parse(await File.ReadAllTextAsync(vanillaJson, ct))!;

        // 2. Fabric
        string? fabricId = FindFabricId();
        if (fabricId == null)
        {
            prog.Report(new Progress("Загрузка Fabric…", 0.03));
            var loaders = JsonNode.Parse(await http.GetStringAsync($"https://meta.fabricmc.net/v2/versions/loader/{McVersion}", ct))!.AsArray();
            var pick = loaders.FirstOrDefault(l => l!["loader"]!["stable"]?.GetValue<bool>() == true) ?? loaders.First();
            string lv = pick!["loader"]!["version"]!.GetValue<string>();
            string profile = await http.GetStringAsync($"https://meta.fabricmc.net/v2/versions/loader/{McVersion}/{lv}/profile/json", ct);
            fabricId = $"fabric-loader-{lv}-{McVersion}";
            Directory.CreateDirectory(Path.GetDirectoryName(VersionJsonPath(fabricId))!);
            await File.WriteAllTextAsync(VersionJsonPath(fabricId), profile, ct);
        }
        var fabric = JsonNode.Parse(await File.ReadAllTextAsync(VersionJsonPath(fabricId), ct))!;

        // 3. Клиент
        var client = vanilla["downloads"]!["client"]!;
        await Dl.FileAsync(http, client["url"]!.GetValue<string>(), Path.Combine(root, "versions", McVersion, McVersion + ".jar"),
            client["size"]?.GetValue<long>() ?? 0, client["sha1"]?.GetValue<string>(), ct);

        // 4. Библиотеки
        var libs = new List<(string url, string path, long size, string? sha1)>();
        var mergedLibraries = LaunchBuilder.MergedLibraries(vanilla, fabric).ToList();
        foreach (var lib in mergedLibraries)
        {
            var d = LaunchBuilder.LibDownload(root, lib);
            if (d != null) libs.Add(d.Value);
            string? classifier = NativeClassifier(lib);
            var native = classifier == null ? null : lib["downloads"]?["classifiers"]?[classifier];
            if (native != null)
            {
                string rel = native["path"]!.GetValue<string>();
                libs.Add((native["url"]!.GetValue<string>(), Path.Combine(root, "libraries", rel.Replace('/', Path.DirectorySeparatorChar)),
                    native["size"]?.GetValue<long>() ?? 0, native["sha1"]?.GetValue<string>()));
            }
        }
        await Dl.ManyAsync(http, libs, "Библиотеки", prog, 0.05, 0.35, ct);
        ExtractNatives(mergedLibraries, Path.Combine(root, "natives", fabricId!));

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
            assets.Add((AssetsUrl + sub + "/" + hash, Path.Combine(root, "assets", "objects", sub, hash), size, null));
        }
        await Dl.ManyAsync(http, assets, "Ресурсы игры", prog, 0.35, 0.80, ct);

        // 6. Java
        string component = vanilla["javaVersion"]?["component"]?.GetValue<string>() ?? "java-runtime-gamma";
        string java = await EnsureJavaAsync(component, prog, ct);
        prog.Report(new Progress("Готово", 1.0));
        return (fabricId, java);
    }

    private static string? NativeClassifier(JsonNode library)
    {
        if (!OperatingSystem.IsWindows()) return null;
        string? template = library["natives"]?["windows"]?.GetValue<string>();
        if (string.IsNullOrWhiteSpace(template)) return null;
        string arch = System.Runtime.InteropServices.RuntimeInformation.OSArchitecture ==
                      System.Runtime.InteropServices.Architecture.X86 ? "32" : "64";
        return template.Replace("${arch}", arch);
    }

    private void ExtractNatives(IEnumerable<JsonNode> libraries, string nativesDir)
    {
        if (Directory.Exists(nativesDir)) Directory.Delete(nativesDir, true);
        Directory.CreateDirectory(nativesDir);
        foreach (var library in libraries)
        {
            string? classifier = NativeClassifier(library);
            var artifact = classifier == null ? null : library["downloads"]?["classifiers"]?[classifier];
            if (artifact == null) continue;
            string rel = artifact["path"]!.GetValue<string>();
            string jar = Path.Combine(root, "libraries", rel.Replace('/', Path.DirectorySeparatorChar));
            if (!File.Exists(jar)) throw new FileNotFoundException("Не найдена нативная библиотека Minecraft: " + rel, jar);
            var excluded = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
            if (library["extract"]?["exclude"] is JsonArray excludes)
                foreach (var item in excludes)
                    if (item != null) excluded.Add(item.GetValue<string>().TrimEnd('/') + "/");
            using var archive = ZipFile.OpenRead(jar);
            foreach (var entry in archive.Entries)
            {
                if (string.IsNullOrEmpty(entry.Name) || excluded.Any(x => entry.FullName.StartsWith(x, StringComparison.OrdinalIgnoreCase))) continue;
                string destination = Path.GetFullPath(Path.Combine(nativesDir, entry.FullName.Replace('/', Path.DirectorySeparatorChar)));
                string prefix = Path.GetFullPath(nativesDir) + Path.DirectorySeparatorChar;
                if (!destination.StartsWith(prefix, StringComparison.OrdinalIgnoreCase))
                    throw new InvalidDataException("Недопустимый путь в нативной библиотеке: " + entry.FullName);
                Directory.CreateDirectory(Path.GetDirectoryName(destination)!);
                entry.ExtractToFile(destination, true);
            }
        }
    }
    private async Task<string> EnsureJavaAsync(string component, IProgress<Progress> prog, CancellationToken ct)
    {
        string platform = RuntimePlatform();
        string home = Path.Combine(root, "runtime", component, platform, component);
        string exe = Path.Combine(home, "bin", OperatingSystem.IsWindows() ? "javaw.exe" : "java");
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
