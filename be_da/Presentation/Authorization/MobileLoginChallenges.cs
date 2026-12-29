using Microsoft.Extensions.Caching.Memory;
using System.Security.Cryptography;
namespace be_da.Presentation.Authorization;
// Single-use challenges, short-lived and bounded by the auth rate limiter.
public sealed class MobileLoginChallenges
{
    private readonly MemoryCache cache = new(new MemoryCacheOptions { SizeLimit = 10000 });
    private readonly object gate = new();
    public string Issue()
    {
        var nonce = Convert.ToHexString(RandomNumberGenerator.GetBytes(32));
        cache.Set(nonce, true, new MemoryCacheEntryOptions { AbsoluteExpirationRelativeToNow = TimeSpan.FromMinutes(5), Size = 1 });
        return nonce;
    }
    public bool Consume(string nonce)
    {
        if (string.IsNullOrEmpty(nonce)) return false;
        lock (gate) {
            if (!cache.TryGetValue(nonce, out _)) return false;
            cache.Remove(nonce);
            return true;
        }
    }
}
