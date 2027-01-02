using System.ComponentModel.DataAnnotations;

namespace be_da.Application.DTOs;

public sealed record CounterSessionRequest(
    Guid RequestId,
    [Range(1, 8)] int Quantity,
    [Range(1, int.MaxValue)] int ReceivedAmount,
    [StringLength(100)] string? CustomerName,
    [EmailAddress, StringLength(254)] string? PlayerEmail,
    bool RequestAssessment = false);
