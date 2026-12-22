using System.Diagnostics;
using System.IO.Compression;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json.Nodes;

namespace ScpLauncher.Core;

public sealed class LaunchOptions
{
    public string Name = "Director", Uuid = "", AccessToken = "0", UserType = "legacy";
    public int RamMb = 4096, Width = 1920, Height = 1080;
}

public static class LaunchBuilder
{
    public static string OfflineUuid(string name)
    {
        var h = MD5.HashData(Encoding.UTF8.GetBytes("OfflinePlayer:" + name));
        h[6] = (byte)((h[6] & 0x0F) | 0x30); h[8] = (byte)((h[8] & 0x3F) | 0x80);
        string x = Convert.ToHexString(h).ToLowerInvariant();
        return $"{x[..8]}-{x[8..12]}-{x[12..16]}-{x[16..20]}-{x[20..]}";
    }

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
                foreach (var f in fo) { features.TryGetValue(f.Key, out bool have); if (have != (f.Value?.GetValue<bool>() ?? false)) match = false; }
            if (match) allowed = r["action"]!.GetValue<string>() == "allow";
        }
        return allowed;
    }

    private static readonly Dictionary<string, bool> NoFeatures = new();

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

    public static (string url, string path, long size, string? sha1)? NativeDownload(string root, JsonNode lib)
    {
        if (!OperatingSystem.IsWindows() || lib["natives"]?["windows"] == null) return null;
        string classifier = lib["natives"]!["windows"]!.GetValue<string>()
            .Replace("$" + "{arch}", Environment.Is64BitOperatingSystem ? "64" : "32");
        var item = lib["downloads"]?["classifiers"]?[classifier];
        if (item == null) return null;
        string rel = item["path"]!.GetValue<string>();
        return (item["url"]!.GetValue<string>(), Path.Combine(root, "libraries", rel.Replace('/', Path.DirectorySeparatorChar)),
            item["size"]?.GetValue<long>() ?? 0, item["sha1"]?.GetValue<string>());
    }

    private static void ExtractNatives(string archive, string target, JsonNode lib)
    {
        var excludes = new HashSet<string>(StringComparer.OrdinalIgnoreCase) { "META-INF/" };
        if (lib["extract"]?["exclude"] is JsonArray arr)
            foreach (var e in arr) if (e != null) excludes.Add(e.GetValue<string>());
        using var zip = ZipFile.OpenRead(archive);
        foreach (var entry in zip.Entries)
        {
            string name = entry.FullName.Replace('\\', '/');
            if (name.EndsWith('/') || excludes.Any(x => name.StartsWith(x, StringComparison.OrdinalIgnoreCase))) continue;
            string dest = Path.GetFullPath(Path.Combine(target, name.Replace('/', Path.DirectorySeparatorChar)));
            string prefix = Path.GetFullPath(target) + Path.DirectorySeparatorChar;
            if (!dest.StartsWith(prefix, StringComparison.OrdinalIgnoreCase)) continue;
            Directory.CreateDirectory(Path.GetDirectoryName(dest)!);
            entry.ExtractToFile(dest, true);
        }
    }

    public static ProcessStartInfo Build(string root, string versionId, string javaPath, LaunchOptions o)
    {
        var child = JsonNode.Parse(File.ReadAllText(Path.Combine(root, "versions", versionId, versionId + ".json")))!;
        string parentId = child["inheritsFrom"]?.GetValue<string>() ?? versionId;
        var parent = parentId == versionId ? child : JsonNode.Parse(File.ReadAllText(Path.Combine(root, "versions", parentId, parentId + ".json")))!;
        string natives = Path.Combine(root, "natives", versionId);
        if (Directory.Exists(natives)) Directory.Delete(natives, true);
        Directory.CreateDirectory(natives);
        var cp = new List<string>();
        foreach (var lib in MergedLibraries(parent, child))
        {
            var d = LibDownload(root, lib);
            if (d != null && File.Exists(d.Value.path)) cp.Add(d.Value.path);
            var native = NativeDownload(root, lib);
            if (native != null && File.Exists(native.Value.path)) ExtractNatives(native.Value.path, natives, lib);
        }
        string clientJar = Path.Combine(root, "versions", parentId, parentId + ".jar");
        if (!File.Exists(clientJar)) throw new FileNotFoundException("Не найден клиент Minecraft. Нажмите «Починить установку».", clientJar);
        cp.Add(clientJar);
        string sep = OperatingSystem.IsWindows() ? ";" : ":";

        var vars = new Dictionary<string, string>
        {
            ["auth_player_name"] = o.Name, ["version_name"] = parentId, ["game_directory"] = root,
            ["assets_root"] = Path.Combine(root, "assets"), ["assets_index_name"] = parent["assetIndex"]!["id"]!.GetValue<string>(),
            ["auth_uuid"] = o.Uuid, ["auth_access_token"] = o.AccessToken, ["clientid"] = "", ["auth_xuid"] = "",
            ["user_type"] = o.UserType, ["version_type"] = "release", ["resolution_width"] = o.Width.ToString(),
            ["resolution_height"] = o.Height.ToString(), ["natives_directory"] = natives, ["launcher_name"] = "ScpFoundationLauncher",
            ["launcher_version"] = "2.1", ["classpath"] = string.Join(sep, cp), ["classpath_separator"] = sep,
            ["library_directory"] = Path.Combine(root, "libraries"),
        };
        var features = new Dictionary<string, bool> { ["has_custom_resolution"] = true };
        var psi = new ProcessStartInfo(javaPath) { WorkingDirectory = root, UseShellExecute = false, CreateNoWindow = true };
        psi.ArgumentList.Add($"-Xmx{Math.Clamp(o.RamMb, 2048, 16384)}M");
        psi.ArgumentList.Add($"-Xms{Math.Min(1024, Math.Clamp(o.RamMb, 2048, 16384) / 2)}M");
        foreach (var a in Args(parent, "jvm", features, vars)) psi.ArgumentList.Add(a);
        if (!ReferenceEquals(parent, child)) foreach (var a in Args(child, "jvm", features, vars)) psi.ArgumentList.Add(a);
        if (!psi.ArgumentList.Any(a => a.StartsWith("-Djava.library.path"))) psi.ArgumentList.Add("-Djava.library.path=" + natives);
        if (!psi.ArgumentList.Contains("-cp") && !psi.ArgumentList.Contains("-classpath")) { psi.ArgumentList.Add("-cp"); psi.ArgumentList.Add(string.Join(sep, cp)); }
        psi.ArgumentList.Add(child["mainClass"]?.GetValue<string>() ?? parent["mainClass"]!.GetValue<string>());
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
            if (val is JsonArray va) { foreach (var x in va) if (x != null) yield return Subst(x.GetValue<string>(), vars); }
            else if (val != null) yield return Subst(val.GetValue<string>(), vars);
        }
    }

    private static string Subst(string s, Dictionary<string, string> vars)
    {
        foreach (var kv in vars) s = s.Replace("$" + "{" + kv.Key + "}", kv.Value);
        return s;
    }
}