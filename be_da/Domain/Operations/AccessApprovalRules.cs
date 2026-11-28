namespace be_da.Domain.Operations;

/// <summary>Account-access decisions shared by the SQL workflow and isolated tests.</summary>
public static class AccessApprovalRules
{
    public static bool CanApprove(string role, string requestedRole, long? scopedVenue, long? requestedVenue) =>
        role == "Owner" || role == "Manager" && requestedRole is "Staff" or "Referee" && requestedVenue == scopedVenue;

    public static bool IsIndependentApprover(bool matchesRequester, bool matchesTarget) =>
        !matchesRequester && !matchesTarget;

    public static bool CanDecide(string? status, bool approve) =>
        status == "pending" || !approve && status == "approved";

    public static bool CanExecute(string? status, bool hasApprover, string action) =>
        hasApprover && (status == "approved" || action == "handover" && status == "verified");

    public static bool MatchesSnapshot(long roleId, object? venue, string? status,
        long approvedRoleId, long? approvedVenue, string? approvedStatus) =>
        roleId == approvedRoleId && Equals(venue, approvedVenue) && status == approvedStatus;

    public static bool CanVerifyRecipient(string action, long targetUserId, long actorId) =>
        action == "handover" && targetUserId == actorId;

    public static bool CanStartVerification(string? status) => status == "provisioned";

    public static bool CanRevokeAdministrator(long otherActiveAdministrators) => otherActiveAdministrators > 0;
}
