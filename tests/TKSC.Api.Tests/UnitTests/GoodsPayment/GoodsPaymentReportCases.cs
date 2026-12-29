using System.Text.Json;
using TKSC.Application.DTOs;
using TKSC.Application.Services;
using TKSC.Domain.Entities;
using TKSC.Domain.Exceptions;
using Xunit;
using Xunit.Abstractions;

namespace TKSC.Api.Tests.UnitTests.GoodsPayment;

// UC-37: goods-order matching. Fixed clock; no database or live gateway.
public sealed class GoodsPaymentReportCases(ITestOutputHelper output)
{
    private static readonly DateTimeOffset Now = new(2026, 11, 27, 0, 0, 0, TimeSpan.Zero);
    private static (Order, Payment, GoodsCheckoutSnapshot, VerifiedBankEvent, GatewayStatus) Example()
    {
        var order = new Order { Id = 3, Status = "PendingPayment", PaymentState = "Pending", TotalAmount = 50000,
            OrderItems = [new() { Id = 1, ProductId = 2, Product = new() { Name = "Cau" }, Quantity = 2, UnitPriceVnd = 25000, SubtotalVnd = 50000 }] };
        var payment = new Payment { Id = 4, GoodsOrderId = 3, Method = "payos", Status = "pending", AmountVnd = 50000, GatewayPaymentLinkId = "link" };
        var snapshot = new GoodsCheckoutSnapshot(Now.AddMinutes(15), 50000, [new(2, "Cau", 2, 25000, 50000)]);
        var bank = new VerifiedBankEvent(4, 50000, "BANK1", "link", "VND", true, "{}");
        return (order, payment, snapshot, bank, new(4, 50000, "PAID", "link", [bank]));
    }
    private void LogInput(Order order, Payment payment, GoodsCheckoutSnapshot snapshot, VerifiedBankEvent bank, GatewayStatus remote)
    {
        output.WriteLine("Input: " + JsonSerializer.Serialize(new {
            order = new { order.Id, order.Status, order.PaymentState, order.TotalAmount,
                lines = order.OrderItems.Select(i => new { i.ProductId, i.Quantity, i.UnitPriceVnd, i.SubtotalVnd }) },
            payment = new { payment.Id, payment.GoodsOrderId, payment.OrderId, payment.Method, payment.Status, payment.AmountVnd, payment.GatewayPaymentLinkId },
            snapshot, bank, remote, now = Now }));
    }

    [Fact]
    public void UTC001_ExactPayment()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: true");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.True(actual);
    }

    [Fact]
    public void UTC002_SocialOrder()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        payment.OrderId = 99;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC003_WrongGoodsOrder()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        payment.GoodsOrderId = 99;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC004_CashMethod()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        payment.Method = "cash";
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC005_WrongEventOrder()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        bank = bank with { OrderCode = 99 };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC006_FailedEvent()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        bank = bank with { Success = false };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC007_WrongCurrency()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        bank = bank with { Currency = "USD" };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC008_Underpayment()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        bank = bank with { Amount = 49999 };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC009_Overpayment()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        bank = bank with { Amount = 50001 };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC010_WrongRemoteOrder()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        remote = remote with { OrderCode = 99 };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC011_WrongRemoteLink()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        remote = remote with { LinkId = "other" };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC012_RemoteUnderpayment()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        remote = remote with { AmountPaid = 49999 };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC013_RemoteOverpayment()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        remote = remote with { AmountPaid = 50001 };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC014_RemotePending()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        remote = remote with { Status = "PENDING" };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC015_WrongSavedLink()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        payment.GatewayPaymentLinkId = "other";
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC016_MissingSavedLink()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        payment.GatewayPaymentLinkId = null;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: true");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.True(actual);
    }

    [Fact]
    public void UTC017_JustBeforeExpiry()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        snapshot = snapshot with { ExpiresAt = Now.AddTicks(1) };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: true");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.True(actual);
    }

    [Fact]
    public void UTC018_AtExpiry()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        snapshot = snapshot with { ExpiresAt = Now };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC019_AfterExpiry()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        snapshot = snapshot with { ExpiresAt = Now.AddTicks(-1) };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC020_CancelledOrder()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.Status = "Cancelled";
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC021_PaidOrder()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.PaymentState = "Paid";
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC022_PaidPayment()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        payment.Status = "paid";
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC023_ChangedTotal()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.TotalAmount = 50001;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC024_ChangedSnapshotAmount()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        snapshot = snapshot with { Amount = 50001 };
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC025_ChangedQuantity()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.OrderItems.First().Quantity = 3;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC026_ChangedProduct()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.OrderItems.First().ProductId = 99;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: false");
        var actual = GoodsPaymentService.CanConfirmTransfer(order, payment, snapshot, bank, remote, Now);
        output.WriteLine("Actual: " + actual.ToString().ToLowerInvariant());
        Assert.False(actual);
    }

    [Fact]
    public void UTC027_ValidCart()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: no exception");
        var actual = Record.Exception(() => GoodsPaymentService.ValidateCart(order));
        output.WriteLine("Actual: " + (actual?.ToString() ?? "no exception"));
        Assert.Null(actual);
    }

    [Fact]
    public void UTC028_EmptyCart()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.OrderItems.Clear();
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: PaymentException; StatusCode=409");
        var actual = Record.Exception(() => GoodsPaymentService.ValidateCart(order));
        output.WriteLine("Actual: " + (actual is PaymentException p ? $"PaymentException; StatusCode={p.StatusCode}; Message={p.Message}" : actual?.ToString() ?? "no exception"));
        var error = Assert.IsType<PaymentException>(actual);
        Assert.Equal(409, error.StatusCode);
        Assert.Equal("Dòng hàng hoặc tổng tiền không hợp lệ. Cần cập nhật lại Cart trước khi thanh toán.", error.Message);
    }

    [Fact]
    public void UTC029_ZeroQuantity()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.OrderItems.First().Quantity = 0;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: PaymentException; StatusCode=409");
        var actual = Record.Exception(() => GoodsPaymentService.ValidateCart(order));
        output.WriteLine("Actual: " + (actual is PaymentException p ? $"PaymentException; StatusCode={p.StatusCode}; Message={p.Message}" : actual?.ToString() ?? "no exception"));
        var error = Assert.IsType<PaymentException>(actual);
        Assert.Equal(409, error.StatusCode);
        Assert.Equal("Dòng hàng hoặc tổng tiền không hợp lệ. Cần cập nhật lại Cart trước khi thanh toán.", error.Message);
    }

    [Fact]
    public void UTC030_NegativeQuantity()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.OrderItems.First().Quantity = -1;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: PaymentException; StatusCode=409");
        var actual = Record.Exception(() => GoodsPaymentService.ValidateCart(order));
        output.WriteLine("Actual: " + (actual is PaymentException p ? $"PaymentException; StatusCode={p.StatusCode}; Message={p.Message}" : actual?.ToString() ?? "no exception"));
        var error = Assert.IsType<PaymentException>(actual);
        Assert.Equal(409, error.StatusCode);
        Assert.Equal("Dòng hàng hoặc tổng tiền không hợp lệ. Cần cập nhật lại Cart trước khi thanh toán.", error.Message);
    }

    [Fact]
    public void UTC031_NegativePrice()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.OrderItems.First().UnitPriceVnd = -1;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: PaymentException; StatusCode=409");
        var actual = Record.Exception(() => GoodsPaymentService.ValidateCart(order));
        output.WriteLine("Actual: " + (actual is PaymentException p ? $"PaymentException; StatusCode={p.StatusCode}; Message={p.Message}" : actual?.ToString() ?? "no exception"));
        var error = Assert.IsType<PaymentException>(actual);
        Assert.Equal(409, error.StatusCode);
        Assert.Equal("Dòng hàng hoặc tổng tiền không hợp lệ. Cần cập nhật lại Cart trước khi thanh toán.", error.Message);
    }

    [Fact]
    public void UTC032_WrongSubtotal()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.OrderItems.First().SubtotalVnd = 49999;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: PaymentException; StatusCode=409");
        var actual = Record.Exception(() => GoodsPaymentService.ValidateCart(order));
        output.WriteLine("Actual: " + (actual is PaymentException p ? $"PaymentException; StatusCode={p.StatusCode}; Message={p.Message}" : actual?.ToString() ?? "no exception"));
        var error = Assert.IsType<PaymentException>(actual);
        Assert.Equal(409, error.StatusCode);
        Assert.Equal("Dòng hàng hoặc tổng tiền không hợp lệ. Cần cập nhật lại Cart trước khi thanh toán.", error.Message);
    }

    [Fact]
    public void UTC033_WrongTotal()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.TotalAmount = 50001;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: PaymentException; StatusCode=409");
        var actual = Record.Exception(() => GoodsPaymentService.ValidateCart(order));
        output.WriteLine("Actual: " + (actual is PaymentException p ? $"PaymentException; StatusCode={p.StatusCode}; Message={p.Message}" : actual?.ToString() ?? "no exception"));
        var error = Assert.IsType<PaymentException>(actual);
        Assert.Equal(409, error.StatusCode);
        Assert.Equal("Dòng hàng hoặc tổng tiền không hợp lệ. Cần cập nhật lại Cart trước khi thanh toán.", error.Message);
    }

    [Fact]
    public void UTC034_ZeroTotal()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.TotalAmount = 0;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: PaymentException; StatusCode=409");
        var actual = Record.Exception(() => GoodsPaymentService.ValidateCart(order));
        output.WriteLine("Actual: " + (actual is PaymentException p ? $"PaymentException; StatusCode={p.StatusCode}; Message={p.Message}" : actual?.ToString() ?? "no exception"));
        var error = Assert.IsType<PaymentException>(actual);
        Assert.Equal(409, error.StatusCode);
        Assert.Equal("Dòng hàng hoặc tổng tiền không hợp lệ. Cần cập nhật lại Cart trước khi thanh toán.", error.Message);
    }

    [Fact]
    public void UTC035_IntegerOverflow()
    {
        var (order, payment, snapshot, bank, remote) = Example();
        order.OrderItems.First().Quantity = 32767; order.OrderItems.First().UnitPriceVnd = int.MaxValue; order.OrderItems.First().SubtotalVnd = 1; order.TotalAmount = 1;
        LogInput(order, payment, snapshot, bank, remote);
        output.WriteLine("Expected: PaymentException; StatusCode=409");
        var actual = Record.Exception(() => GoodsPaymentService.ValidateCart(order));
        output.WriteLine("Actual: " + (actual is PaymentException p ? $"PaymentException; StatusCode={p.StatusCode}; Message={p.Message}" : actual?.ToString() ?? "no exception"));
        var error = Assert.IsType<PaymentException>(actual);
        Assert.Equal(409, error.StatusCode);
        Assert.Equal("Dòng hàng hoặc tổng tiền không hợp lệ. Cần cập nhật lại Cart trước khi thanh toán.", error.Message);
    }
}
