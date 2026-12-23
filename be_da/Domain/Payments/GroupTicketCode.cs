namespace TKSC.Domain.Payments;

public static class GroupTicketCode
{
    private const string GroupPrefix = "GRP-";
    private const string LateGroupPrefix = LateEntryRules.CodePrefix + GroupPrefix;
    public const string GuestPrefix = "GUEST-";
    internal const string LateGuestPrefix = GuestPrefix + LateEntryRules.CodePrefix;

    public static string New(bool late) => $"{(late ? LateGroupPrefix : GroupPrefix)}{Guid.NewGuid():N}";

    public static string Guest(string groupCode, int seat) => LateEntryRules.IsLate(groupCode)
        ? $"{LateGuestPrefix}{groupCode[LateGroupPrefix.Length..]}-{seat}"
        : $"{GuestPrefix}{groupCode[GroupPrefix.Length..]}-{seat}";

    public static bool IsGroup(string? code) => HasGroupId(code, GroupPrefix) || HasGroupId(code, LateGroupPrefix);

    public static bool IsGuest(string? code) => HasGuestSeat(code, GuestPrefix) || HasGuestSeat(code, LateGuestPrefix);

    public static string? GetGroup(string? code)
    {
        if (IsGroup(code))
            return code;
        if (HasGuestSeat(code, LateGuestPrefix))
            return LateGroupPrefix + code!.Substring(LateGuestPrefix.Length, 32);
        return HasGuestSeat(code, GuestPrefix) ? GroupPrefix + code!.Substring(GuestPrefix.Length, 32) : null;
    }

    private static bool HasGroupId(string? code, string prefix) =>
        code?.Length == prefix.Length + 32 && code.StartsWith(prefix, StringComparison.Ordinal)
            && Guid.TryParseExact(code.AsSpan(prefix.Length), "N", out _);

    private static bool HasGuestSeat(string? code, string prefix) =>
        code?.Length == prefix.Length + 34 && code.StartsWith(prefix, StringComparison.Ordinal)
            && code[^2] == '-' && code[^1] is >= '2' and <= '8'
            && Guid.TryParseExact(code.AsSpan(prefix.Length, 32), "N", out _);
}
