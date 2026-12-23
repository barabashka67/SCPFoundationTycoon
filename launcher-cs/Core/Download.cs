using System.Net.Http.Headers;
using System.Security.Cryptography;

namespace ScpLauncher.Core;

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
