using System.Net.Http.Json;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;

namespace ScpLauncher.Core;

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
