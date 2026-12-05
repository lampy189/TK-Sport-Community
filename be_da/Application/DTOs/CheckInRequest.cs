using be_da.Application.DTOs;

namespace be_da.Application.DTOs;
public record CheckInRequest(string? TicketCode, long? SessionId = null, long? ExpectedTicketId = null);
