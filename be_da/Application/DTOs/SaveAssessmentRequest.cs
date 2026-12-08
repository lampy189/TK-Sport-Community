using TKSC.Domain.Exceptions;

namespace TKSC.Application.DTOs;
public sealed record SaveAssessmentRequest(long Revision, short? OverallScore, string? Comment = null);
