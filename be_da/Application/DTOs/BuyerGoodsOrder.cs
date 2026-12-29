using TKSC.Domain.Payments;
using TKSC.Domain.Exceptions;
using TKSC.Application.Interfaces.Repositories;
using TKSC.Application.DTOs.Persistence;
using TKSC.Domain.Entities;

namespace TKSC.Application.DTOs;
public sealed record BuyerGoodsOrder(long Id, string OrderCode, int TotalAmount, string Status, string? PaymentState, string? HandoverState, IReadOnlyList<GoodsLine> Lines, bool CanCancel = false)
{
    public VatBreakdown? Vat => VatBreakdown.From(OrderCode, TotalAmount, Lines.Sum(x => VatBreakdown.Net(x.UnitPriceVnd) * x.Quantity));
}
