namespace TKSC.Domain.Assessments;

public static class OverallSkillScore
{
    public static bool IsValid(short? score) => score is >= 1 and <= 10;

    public static int FromStoredScore(int score) => Math.Clamp(score / 10 + 1, 1, 10);

    // Store at the center of each existing 100-point bucket to keep historical ratings comparable.
    public static short ToStoredScore(short score) => IsValid(score)
        ? (short)(score * 10 - 5)
        : throw new ArgumentOutOfRangeException(nameof(score));
}
