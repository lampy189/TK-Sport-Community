namespace TKSC.Domain.Assessments;

public static class SessionSkillRange
{
    public const int MaximumDifference = 1;
    public const string BookingMessage = "Trình độ của bạn cần cùng mức hoặc chênh tối đa một mức so với buổi chơi.";

    private static int? TargetLevel(string? band)
    {
        var value = band?.Trim().ToUpperInvariant();
        if (int.TryParse(value, out var points) && points is >= 1 and <= 10)
            return (points + 1) / 2;
        return value is { Length: 2 } && value[0] is 'B' or 'P' && value[1] is >= '1' and <= '5'
            ? value[1] - '0'
            : null;
    }

    public static string Title(string? band) => TargetLevel(band) switch
    {
        1 => "Yếu", 2 => "Trung bình", 3 => "Trung bình khá", 4 => "Khá", 5 => "Tốt",
        _ => "Mọi trình độ"
    };

    public static bool Allows(string? band, short? score)
    {
        var target = TargetLevel(band);
        return target is null || (score is short raw &&
            Math.Abs(Math.Clamp(raw / 20 + 1, 1, 5) - target.Value) <= MaximumDifference);
    }
}
