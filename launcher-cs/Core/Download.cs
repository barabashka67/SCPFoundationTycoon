using System.Net.Http.Headers;
using System.Security.Cryptography;

namespace ScpLauncher.Core;

public sealed record Progress(string Status, double Fraction);

public static class Dl
{
    public static HttpClient CreateClient()
    {
        var c = new HttpClient { Timeout = TimeSpan.FromMinutes(5) };
        c.DefaultRequestHeaders.UserAgent.Add(new ProductInfoHeaderValue("ScpFoundationLauncher", "2.1"));
        return c;
    }

    private static bool Valid(string path, long size, string? sha1)
    {
        var fi = new FileInfo(path);
        if (!fi.Exists || fi.Length == 0 || (size > 0 && fi.Length != size)) return false;
        if (string.IsNullOrWhiteSpace(sha1)) return true;
        try
        {
            string actual = Convert.ToHexString(SHA1.HashData(File.ReadAllBytes(path))).ToLowerInvariant();
            return actual.Equals(sha1, StringComparison.OrdinalIgnoreCase);
        }
        catch { return false; }
    }

    public static async Task FileAsync(HttpClient http, string url, string path, long size, string? sha1, CancellationToken ct)
    {
        if (Valid(path, size, sha1)) return;
        Directory.CreateDirectory(Path.GetDirectoryName(path)!);
        Exception? last = null;
        string tmp = path + ".part";
        for (int attempt = 0; attempt < 3; attempt++)
        {
            try
            {
                if (File.Exists(tmp)) File.Delete(tmp);
                using (var resp = await http.GetAsync(url, HttpCompletionOption.ResponseHeadersRead, ct))
                {
                    resp.EnsureSuccessStatusCode();
                    await using var src = await resp.Content.ReadAsStreamAsync(ct);
                    await using var dst = File.Create(tmp);
                    await src.CopyToAsync(dst, ct);
                }
                if (!Valid(tmp, size, sha1))
                    throw new IOException("Размер или контрольная сумма загруженного файла не совпадает: " + url);
                File.Move(tmp, path, true);
                return;
            }
            catch (Exception e) when (e is not OperationCanceledException)
            {
                last = e;
                try { if (File.Exists(tmp)) File.Delete(tmp); } catch { }
                await Task.Delay(400 * (attempt + 1), ct);
            }
        }
        throw new IOException("Не удалось скачать или проверить " + url + ": " + last?.Message, last);
    }

    public static async Task ManyAsync(HttpClient http, IReadOnlyList<(string url, string path, long size, string? sha1)> files,
        string status, IProgress<Progress> prog, double from, double to, CancellationToken ct)
    {
        if (files.Count == 0) return;
        int done = 0; using var gate = new SemaphoreSlim(12);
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