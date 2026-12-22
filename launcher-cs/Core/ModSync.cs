using System.Security.Cryptography;
using System.Text.Json.Nodes;

namespace ScpLauncher.Core;

/// <summary>В папке mods остаются только наш мод и Fabric API.</summary>
public static class ModSync
{
    public static async Task SyncAsync(string gameDir, Stream? bundledMod, string modFileName, HttpClient http, IProgress<Progress> prog, CancellationToken ct)
    {
        string mods = Path.Combine(gameDir, "mods");
        Directory.CreateDirectory(mods);
        if (bundledMod == null) throw new InvalidOperationException("Мод не вшит в лаунчер (нет mod.jar). Пересоберите лаунчер.");

        string? api = Directory.GetFiles(mods, "fabric-api*.jar").FirstOrDefault();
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
