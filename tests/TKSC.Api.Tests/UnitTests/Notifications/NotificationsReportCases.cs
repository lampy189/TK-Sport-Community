using System.Text.Json;
using TKSC.Application.DTOs;
using TKSC.Application.DTOs.Persistence;
using TKSC.Application.Interfaces.Repositories;
using TKSC.Application.Services;
using TKSC.Application.Services.Notifications;
using TKSC.Domain.Entities;
using TKSC.Domain.Exceptions;
using Xunit;
using Xunit.Abstractions;

namespace TKSC.Api.Tests.UnitTests.Notifications;

public sealed class NotificationsReportCases(ITestOutputHelper output)
{

    [Fact]
    public void UTC001_Confirmed()
    {
        var input = JsonDocument.Parse("{\"before\":\"pending\",\"after\":\"confirmed\",\"oldOrder\":\"pending\",\"newOrder\":\"paid\"}").RootElement;
        var expected = JsonDocument.Parse("\"ticket_paid\"").RootElement;
        Check(input,expected,TicketNotifications.Event("pending","confirmed","pending","paid"));

    }

    [Fact]
    public void UTC002_PaidCancellation()
    {
        var input = JsonDocument.Parse("{\"before\":\"confirmed\",\"after\":\"cancelled\",\"oldOrder\":\"paid\",\"newOrder\":\"paid\"}").RootElement;
        var expected = JsonDocument.Parse("\"ticket_refund_requested\"").RootElement;
        Check(input,expected,TicketNotifications.Event("confirmed","cancelled","paid","paid"));

    }

    [Fact]
    public void UTC003_UnpaidCancellation()
    {
        var input = JsonDocument.Parse("{\"before\":\"pending\",\"after\":\"cancelled\",\"oldOrder\":\"pending\",\"newOrder\":\"cancelled\"}").RootElement;
        var expected = JsonDocument.Parse("\"ticket_cancelled\"").RootElement;
        Check(input,expected,TicketNotifications.Event("pending","cancelled","pending","cancelled"));

    }

    [Fact]
    public void UTC004_CheckedIn()
    {
        var input = JsonDocument.Parse("{\"before\":\"confirmed\",\"after\":\"checkedin\",\"oldOrder\":\"paid\",\"newOrder\":\"paid\"}").RootElement;
        var expected = JsonDocument.Parse("\"ticket_checked_in\"").RootElement;
        Check(input,expected,TicketNotifications.Event("confirmed","checkedin","paid","paid"));

    }

    [Fact]
    public void UTC005_Expired()
    {
        var input = JsonDocument.Parse("{\"before\":\"reserved\",\"after\":\"expired\",\"oldOrder\":\"pending\",\"newOrder\":\"expired\"}").RootElement;
        var expected = JsonDocument.Parse("\"ticket_expired\"").RootElement;
        Check(input,expected,TicketNotifications.Event("reserved","expired","pending","expired"));

    }

    [Fact]
    public void UTC006_PaymentReview()
    {
        var input = JsonDocument.Parse("{\"before\":\"reserved\",\"after\":\"reserved\",\"oldOrder\":\"pending\",\"newOrder\":\"review_required\"}").RootElement;
        var expected = JsonDocument.Parse("\"ticket_payment_review\"").RootElement;
        Check(input,expected,TicketNotifications.Event("reserved","reserved","pending","review_required"));

    }

    [Fact]
    public void UTC007_Unchanged()
    {
        var input = JsonDocument.Parse("{\"before\":\"confirmed\",\"after\":\"confirmed\",\"oldOrder\":\"paid\",\"newOrder\":\"paid\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Check(input,expected,TicketNotifications.Event("confirmed","confirmed","paid","paid"));

    }

    [Fact]
    public void UTC008_RepeatedReview()
    {
        var input = JsonDocument.Parse("{\"before\":\"reserved\",\"after\":\"reserved\",\"oldOrder\":\"review_required\",\"newOrder\":\"review_required\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Check(input,expected,TicketNotifications.Event("reserved","reserved","review_required","review_required"));

    }

    [Fact]
    public void UTC009_CaseInsensitive()
    {
        var input = JsonDocument.Parse("{\"before\":\"PENDING\",\"after\":\"CONFIRMED\",\"oldOrder\":\"PENDING\",\"newOrder\":\"PAID\"}").RootElement;
        var expected = JsonDocument.Parse("\"ticket_paid\"").RootElement;
        Check(input,expected,TicketNotifications.Event("PENDING","CONFIRMED","PENDING","PAID"));

    }

    [Fact]
    public void UTC010_UnknownTransition()
    {
        var input = JsonDocument.Parse("{\"before\":\"confirmed\",\"after\":\"unknown\",\"oldOrder\":\"paid\",\"newOrder\":\"paid\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Check(input,expected,TicketNotifications.Event("confirmed","unknown","paid","paid"));

    }

    [Fact]
    public void UTC011_OneRecipient()
    {
        var input = JsonDocument.Parse("{\"kind\":\"ticket_paid\",\"ticketId\":41,\"recipients\":[7]}").RootElement;
        var expected = JsonDocument.Parse("{\"count\":3,\"web\":1,\"email\":1,\"push\":1}").RootElement;
        var items=TicketNotifications.Create("ticket_paid",41,new long[]{7}).ToList();

Check(input,expected,new {count=items.Count,web=items.Count(n=>n.Channel=="web"&&n.Status=="unread"),email=items.Count(n=>n.Channel=="email"&&n.Status=="pending"),push=items.Count(n=>n.Channel=="push"&&n.Status=="pending")});

Assert.All(items,n=>{Assert.Equal(41L,n.ReferenceId);
        Assert.Equal("ticket_paid",n.ReferenceType);
        Assert.Contains(n.UserId,new long[]{7});
        Assert.Equal("Thanh toán thành công. Vé #41 đã được xác nhận, QR vào sân đã sẵn sàng.",n.Title);
        });

Assert.Equal(items.Count,items.Select(n=>(n.UserId,n.Channel)).Distinct().Count());

    }

    [Fact]
    public void UTC012_TwoRecipients()
    {
        var input = JsonDocument.Parse("{\"kind\":\"ticket_paid\",\"ticketId\":41,\"recipients\":[7,8]}").RootElement;
        var expected = JsonDocument.Parse("{\"count\":6,\"web\":2,\"email\":2,\"push\":2}").RootElement;
        var items=TicketNotifications.Create("ticket_paid",41,new long[]{7,8}).ToList();

Check(input,expected,new {count=items.Count,web=items.Count(n=>n.Channel=="web"&&n.Status=="unread"),email=items.Count(n=>n.Channel=="email"&&n.Status=="pending"),push=items.Count(n=>n.Channel=="push"&&n.Status=="pending")});

Assert.All(items,n=>{Assert.Equal(41L,n.ReferenceId);
        Assert.Equal("ticket_paid",n.ReferenceType);
        Assert.Contains(n.UserId,new long[]{7,8});
        Assert.Equal("Thanh toán thành công. Vé #41 đã được xác nhận, QR vào sân đã sẵn sàng.",n.Title);
        });

Assert.Equal(items.Count,items.Select(n=>(n.UserId,n.Channel)).Distinct().Count());

    }

    [Fact]
    public void UTC013_DuplicateRecipient()
    {
        var input = JsonDocument.Parse("{\"kind\":\"ticket_paid\",\"ticketId\":41,\"recipients\":[7,7]}").RootElement;
        var expected = JsonDocument.Parse("{\"count\":3,\"web\":1,\"email\":1,\"push\":1}").RootElement;
        var items=TicketNotifications.Create("ticket_paid",41,new long[]{7,7}).ToList();

Check(input,expected,new {count=items.Count,web=items.Count(n=>n.Channel=="web"&&n.Status=="unread"),email=items.Count(n=>n.Channel=="email"&&n.Status=="pending"),push=items.Count(n=>n.Channel=="push"&&n.Status=="pending")});

Assert.All(items,n=>{Assert.Equal(41L,n.ReferenceId);
        Assert.Equal("ticket_paid",n.ReferenceType);
        Assert.Contains(n.UserId,new long[]{7,7});
        Assert.Equal("Thanh toán thành công. Vé #41 đã được xác nhận, QR vào sân đã sẵn sàng.",n.Title);
        });

Assert.Equal(items.Count,items.Select(n=>(n.UserId,n.Channel)).Distinct().Count());

    }

    [Fact]
    public void UTC014_NoRecipients()
    {
        var input = JsonDocument.Parse("{\"kind\":\"ticket_paid\",\"ticketId\":41,\"recipients\":[]}").RootElement;
        var expected = JsonDocument.Parse("{\"count\":0,\"web\":0,\"email\":0,\"push\":0}").RootElement;
        var items=TicketNotifications.Create("ticket_paid",41,new long[]{}).ToList();

Check(input,expected,new {count=items.Count,web=items.Count(n=>n.Channel=="web"&&n.Status=="unread"),email=items.Count(n=>n.Channel=="email"&&n.Status=="pending"),push=items.Count(n=>n.Channel=="push"&&n.Status=="pending")});

Assert.All(items,n=>{Assert.Equal(41L,n.ReferenceId);
        Assert.Equal("ticket_paid",n.ReferenceType);
        Assert.Contains(n.UserId,new long[]{});
        Assert.Equal("Thanh toán thành công. Vé #41 đã được xác nhận, QR vào sân đã sẵn sàng.",n.Title);
        });

Assert.Equal(items.Count,items.Select(n=>(n.UserId,n.Channel)).Distinct().Count());

    }

    [Fact]
    public void UTC015_ticket_refund_requested()
    {
        var input = JsonDocument.Parse("{\"kind\":\"ticket_refund_requested\",\"ticketId\":41}").RootElement;
        var expected = JsonDocument.Parse("\"Đã hủy vé #41. Yêu cầu hoàn tiền đang chờ nhân viên xử lý; tiền chưa được hoàn ngay.\"").RootElement;
        Check(input,expected,TicketNotifications.Title("ticket_refund_requested",41));

    }

    [Fact]
    public void UTC016_ticket_staff_reply()
    {
        var input = JsonDocument.Parse("{\"kind\":\"ticket_staff_reply\",\"ticketId\":41}").RootElement;
        var expected = JsonDocument.Parse("\"Staff đã phản hồi về vé #41. Mở Vé của tôi để xem trao đổi.\"").RootElement;
        Check(input,expected,TicketNotifications.Title("ticket_staff_reply",41));

    }

    [Fact]
    public void UTC017_ticket_refund_failed()
    {
        var input = JsonDocument.Parse("{\"kind\":\"ticket_refund_failed\",\"ticketId\":41}").RootElement;
        var expected = JsonDocument.Parse("\"Khoản hoàn của vé #41 đang gặp lỗi, nhân sự đang đối soát. Chưa xác nhận hoàn tất.\"").RootElement;
        Check(input,expected,TicketNotifications.Title("ticket_refund_failed",41));

    }

    [Fact]
    public void UTC018_TicketLink()
    {
        var input = JsonDocument.Parse("{\"id\":41}").RootElement;
        var expected = JsonDocument.Parse("\"/player/home?view=tickets&ticketId=41\"").RootElement;
        Check(input,expected,NotificationLinks.Ticket(41));

    }

    [Fact]
    public void UTC019_GoodsOrderLink()
    {
        var input = JsonDocument.Parse("{\"id\":41}").RootElement;
        var expected = JsonDocument.Parse("\"/player/home?view=goods&goodsOrderId=41\"").RootElement;
        Check(input,expected,NotificationLinks.GoodsOrder(41));

    }

    [Fact]
    public void UTC020_HttpsOrigin()
    {
        var input = JsonDocument.Parse("{\"origin\":\"https://example.test/\",\"path\":\"/player/home\"}").RootElement;
        var expected = JsonDocument.Parse("\"https://example.test/player/home\"").RootElement;
        Check(input,expected,NotificationLinks.Absolute("https://example.test/","/player/home"));

    }

    [Fact]
    public void UTC021_LocalhostOrigin()
    {
        var input = JsonDocument.Parse("{\"origin\":\"http://localhost:5173\",\"path\":\"/player/home\"}").RootElement;
        var expected = JsonDocument.Parse("\"http://localhost:5173/player/home\"").RootElement;
        Check(input,expected,NotificationLinks.Absolute("http://localhost:5173","/player/home"));

    }

    [Fact]
    public void UTC022_RemoteHttpRejected()
    {
        var input = JsonDocument.Parse("{\"origin\":\"http://example.test\",\"path\":\"/player/home\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<InvalidOperationException>(input,()=>NotificationLinks.Absolute("http://example.test","/player/home"),null,"Configure a valid HTTPS website URL (HTTP is allowed only for localhost).");

    }

    [Fact]
    public void UTC023_CredentialsRejected()
    {
        var input = JsonDocument.Parse("{\"origin\":\"https://user:pass@example.test\",\"path\":\"/player/home\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<InvalidOperationException>(input,()=>NotificationLinks.Absolute("https://user:pass@example.test","/player/home"),null,"Configure a valid HTTPS website URL (HTTP is allowed only for localhost).");

    }

    [Fact]
    public void UTC024_QueryRejected()
    {
        var input = JsonDocument.Parse("{\"origin\":\"https://example.test?x=1\",\"path\":\"/player/home\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<InvalidOperationException>(input,()=>NotificationLinks.Absolute("https://example.test?x=1","/player/home"),null,"Configure a valid HTTPS website URL (HTTP is allowed only for localhost).");

    }

    [Fact]
    public void UTC025_FragmentRejected()
    {
        var input = JsonDocument.Parse("{\"origin\":\"https://example.test#fragment\",\"path\":\"/player/home\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<InvalidOperationException>(input,()=>NotificationLinks.Absolute("https://example.test#fragment","/player/home"),null,"Configure a valid HTTPS website URL (HTTP is allowed only for localhost).");

    }

    [Fact]
    public void UTC026_MissingOriginRejected()
    {
        var input = JsonDocument.Parse("{\"origin\":null,\"path\":\"/player/home\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<InvalidOperationException>(input,()=>NotificationLinks.Absolute(null,"/player/home"),null,"Configure a valid HTTPS website URL (HTTP is allowed only for localhost).");

    }

    [Fact]
    public async Task UTC027_ListItems()
    {
        var input = JsonDocument.Parse("{\"userId\":7,\"empty\":false}").RootElement;
        var expected = JsonDocument.Parse("{\"count\":1,\"unread\":1,\"cursor\":9}").RootElement;
        var repo=new NotificationRepo();
        var page=await new NotificationService(repo).ListAsync(7,default);
        Check(input,expected,new {count=page.Items.Count,unread=page.Unread,cursor=page.Cursor});
        Assert.Equal(2,repo.Users.Count);
        Assert.All(repo.Users,id=>Assert.Equal(7,id));

    }

    [Fact]
    public async Task UTC028_EmptyList()
    {
        var input = JsonDocument.Parse("{\"userId\":7,\"empty\":true}").RootElement;
        var expected = JsonDocument.Parse("{\"count\":0,\"unread\":0,\"cursor\":0}").RootElement;
        var repo=new NotificationRepo();
        repo.Items=[];
        repo.Unread=0;
        var page=await new NotificationService(repo).ListAsync(7,default);
        Check(input,expected,new {count=page.Items.Count,unread=page.Unread,cursor=page.Cursor});
        Assert.Equal(2,repo.Users.Count);
        Assert.All(repo.Users,id=>Assert.Equal(7,id));

    }

    [Fact]
    public async Task UTC029_MarkReadFound()
    {
        var input = JsonDocument.Parse("{\"userId\":7,\"id\":9,\"affectedRows\":1}").RootElement;
        var expected = JsonDocument.Parse("true").RootElement;
        var repo=new NotificationRepo{Affected=1};
        Check(input,expected,await new NotificationService(repo).MarkReadAsync(7,9,default));
        Assert.Equal((7L,9L),repo.Marked);

    }

    [Fact]
    public async Task UTC030_MarkReadMissing()
    {
        var input = JsonDocument.Parse("{\"userId\":7,\"id\":9,\"affectedRows\":0}").RootElement;
        var expected = JsonDocument.Parse("false").RootElement;
        var repo=new NotificationRepo{Affected=0};
        Check(input,expected,await new NotificationService(repo).MarkReadAsync(7,9,default));
        Assert.Equal((7L,9L),repo.Marked);

    }

    [Fact]
    public async Task UTC031_MarkAllRead()
    {
        var input = JsonDocument.Parse("{\"userId\":7}").RootElement;
        var expected = JsonDocument.Parse("7").RootElement;
        var repo=new NotificationRepo();
        await new NotificationService(repo).MarkAllReadAsync(7,default);
        Check(input,expected,repo.AllReadUser);

    }

    [Fact]
    public async Task UTC032_InactiveStream()
    {
        var input = JsonDocument.Parse("{\"userId\":7,\"active\":false}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        var repo=new NotificationRepo{Active=false};
        Check(input,expected,await new NotificationService(repo).StreamSnapshotAsync(7,default));
        Assert.Single(repo.Users);
        Assert.Equal(7,repo.Users[0]);

    }

    [Fact]
    public async Task UTC033_ActiveStream()
    {
        var input = JsonDocument.Parse("{\"userId\":7,\"active\":true}").RootElement;
        var expected = JsonDocument.Parse("{\"items\":[{\"id\":9,\"title\":\"Test notification\",\"referenceId\":41,\"referenceType\":\"ticket_paid\",\"status\":\"unread\"}],\"unread\":1}").RootElement;
        var repo=new NotificationRepo();
        var actual=await new NotificationService(repo).StreamSnapshotAsync(7,default);
        Check(input,expected,JsonDocument.Parse(actual!).RootElement);
        Assert.Equal(3,repo.Users.Count);
        Assert.All(repo.Users,id=>Assert.Equal(7,id));

    }

    private static readonly JsonSerializerOptions JsonOptions = new() { WriteIndented = true, Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping };
    private void Print(string label, object? value)
    {
        output.WriteLine(label + ":");
        foreach (var line in JsonSerializer.Serialize(value, JsonOptions).Split('\n'))
            for (var start = 0; start < Math.Max(1, line.Length); start += 100)
                output.WriteLine(line.Substring(start, Math.Min(100, line.Length - start)));
    }
    private void Check(JsonElement input, JsonElement expected, object? actual)
    {
        Print("Input", input);
        Print("Expected", expected);
        Print("Actual", actual);
        Assert.Equal(JsonSerializer.Serialize(expected), JsonSerializer.Serialize(actual));
    }
    private void Reject<T>(JsonElement input, Action action, int? status, string message) where T : Exception
    {
        Print("Input", input);
        Print("Expected", new { exception = typeof(T).Name, status, message });
        var actual = Record.Exception(action);
        Print("Actual", new { exception = actual?.GetType().Name, status = (actual as PaymentException)?.StatusCode, message = actual?.Message });
        var error = Assert.IsType<T>(actual);
        Assert.Equal(message, error.Message);
        if (status.HasValue) Assert.Equal(status, ((PaymentException)(Exception)error).StatusCode);
    }
    private async Task RejectAsync(JsonElement input, Func<Task> action, int status, string message)
    {
        Print("Input", input);
        Print("Expected", new { exception = "PaymentException", status, message });
        var actual = await Record.ExceptionAsync(action);
        Print("Actual", new { exception = actual?.GetType().Name, status = (actual as PaymentException)?.StatusCode, message = actual?.Message });
        var error = Assert.IsType<PaymentException>(actual);
        Assert.Equal(status, error.StatusCode);
        Assert.Equal(message, error.Message);
    }

    private sealed class NotificationRepo : INotificationRepository
    {
        public IReadOnlyList<NotificationItem> Items = [new(9, "Test notification", 41, "ticket_paid", "unread")];
        public int Unread=1, Affected=1;
        public bool Active=true;
        public List<long> Users=[];
        public (long,long) Marked;
        public long AllReadUser;
        public Task<IReadOnlyList<NotificationItem>> ListAsync(long id,CancellationToken ct) {Users.Add(id);return Task.FromResult(Items);}
        public Task<int> UnreadAsync(long id,CancellationToken ct) {Users.Add(id);return Task.FromResult(Unread);}
        public Task<int> MarkReadAsync(long user,long id,CancellationToken ct) {Marked=(user,id);return Task.FromResult(Affected);}
        public Task MarkAllReadAsync(long id,CancellationToken ct) {AllReadUser=id;return Task.CompletedTask;}
        public Task<bool> IsActiveAsync(long id,CancellationToken ct) {Users.Add(id);return Task.FromResult(Active);}
    }
}
