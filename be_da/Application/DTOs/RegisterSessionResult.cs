using TKSC.Domain.Payments;
using System.ComponentModel.DataAnnotations;

namespace be_da.Application.DTOs;
public sealed record RegisterSessionResult(bool Success, string? ErrorCode, string? Message, string? Reason = null, long? OrderId = null, string? OrderCode = null, long? TicketId = null, string? TicketCode = null, int? AmountVnd = null, DateTimeOffset? ExpiresAt = null, int? Quantity = null, bool WholeCourt = false)
{
    [System.Text.Json.Serialization.JsonIgnore]
    public int? BeforeVatVnd { get; init; }
    public VatBreakdown? Vat => AmountVnd is int amount ? VatBreakdown.From(OrderCode, amount, BeforeVatVnd) : null;
}
