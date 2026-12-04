using System.Buffers.Binary;

namespace be_da.Application.Validators;

public static class ImageUploadRules
{
    public const int MaxBytes = 2 * 1024 * 1024;

    public static string? DetectContentType(ReadOnlySpan<byte> bytes)
    {
        if (bytes.Length >= 16 && bytes[..3].SequenceEqual(new byte[] { 0xFF, 0xD8, 0xFF }) &&
            bytes[^2..].SequenceEqual(new byte[] { 0xFF, 0xD9 }))
            return "image/jpeg";
        if (bytes.Length >= 45 && bytes[..8].SequenceEqual(new byte[] { 137, 80, 78, 71, 13, 10, 26, 10 }) &&
            bytes[12..16].SequenceEqual("IHDR"u8) && bytes[^8..^4].SequenceEqual("IEND"u8))
            return "image/png";
        if (bytes.Length >= 24 && bytes[..4].SequenceEqual("RIFF"u8) && bytes[8..12].SequenceEqual("WEBP"u8) &&
            BinaryPrimitives.ReadUInt32LittleEndian(bytes[4..8]) == bytes.Length - 8 &&
            (bytes[12..16].SequenceEqual("VP8 "u8) || bytes[12..16].SequenceEqual("VP8L"u8) || bytes[12..16].SequenceEqual("VP8X"u8)))
            return "image/webp";
        return null;
    }
}
