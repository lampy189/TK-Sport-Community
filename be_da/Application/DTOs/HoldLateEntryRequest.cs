namespace be_da.Application.DTOs;
public sealed record HoldLateEntryRequest(long ExpectedRevision, int Quantity = 1, bool RequestAssessment = false);
