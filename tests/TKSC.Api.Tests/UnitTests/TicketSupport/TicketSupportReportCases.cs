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

namespace TKSC.Api.Tests.UnitTests.TicketSupport;

public sealed class TicketSupportReportCases(ITestOutputHelper output)
{

    [Fact]
    public void UTC001_Report_payment()
    {
        var input = JsonDocument.Parse("{\"category\":\"payment\",\"content\":\"  Court issue details  \"}").RootElement;
        var expected = JsonDocument.Parse("\"[Báo cáo sự cố · Thanh toán lỗi]\\nCourt issue details\"").RootElement;
        Check(input,expected,TicketSupportRules.Report("payment","  Court issue details  "));

    }

    [Fact]
    public void UTC002_Report_court()
    {
        var input = JsonDocument.Parse("{\"category\":\"court\",\"content\":\"  Court issue details  \"}").RootElement;
        var expected = JsonDocument.Parse("\"[Báo cáo sự cố · Sân hỏng]\\nCourt issue details\"").RootElement;
        Check(input,expected,TicketSupportRules.Report("court","  Court issue details  "));

    }

    [Fact]
    public void UTC003_Report_flood()
    {
        var input = JsonDocument.Parse("{\"category\":\"flood\",\"content\":\"  Court issue details  \"}").RootElement;
        var expected = JsonDocument.Parse("\"[Báo cáo sự cố · Sân ngập]\\nCourt issue details\"").RootElement;
        Check(input,expected,TicketSupportRules.Report("flood","  Court issue details  "));

    }

    [Fact]
    public void UTC004_Report_refund()
    {
        var input = JsonDocument.Parse("{\"category\":\"refund\",\"content\":\"  Court issue details  \"}").RootElement;
        var expected = JsonDocument.Parse("\"[Báo cáo sự cố · Chậm hoàn / thiếu quỹ hoàn]\\nCourt issue details\"").RootElement;
        Check(input,expected,TicketSupportRules.Report("refund","  Court issue details  "));

    }

    [Fact]
    public void UTC005_Report_other()
    {
        var input = JsonDocument.Parse("{\"category\":\"other\",\"content\":\"  Court issue details  \"}").RootElement;
        var expected = JsonDocument.Parse("\"[Báo cáo sự cố · Sự cố khác]\\nCourt issue details\"").RootElement;
        Check(input,expected,TicketSupportRules.Report("other","  Court issue details  "));

    }

    [Fact]
    public void UTC006_BelowMinimum()
    {
        var input = JsonDocument.Parse("{\"category\":\"court\",\"content\":\"a × 9\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<PaymentException>(input,()=>TicketSupportRules.Report("court",new string('a',9)),400,"Mô tả sự cố từ 10 đến 1800 ký tự.");

    }

    [Fact]
    public void UTC007_AtMinimum()
    {
        var input = JsonDocument.Parse("{\"category\":\"court\",\"content\":\"a × 10\"}").RootElement;
        var expected = JsonDocument.Parse("\"[Báo cáo sự cố · Sân hỏng]\\naaaaaaaaaa\"").RootElement;
        Check(input,expected,TicketSupportRules.Report("court",new string('a',10)));

    }

    [Fact]
    public void UTC008_AtMaximum()
    {
        var input = JsonDocument.Parse("{\"category\":\"court\",\"content\":\"a × 1800\"}").RootElement;
        var expected = JsonDocument.Parse("\"[Báo cáo sự cố · Sân hỏng]\\naaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"").RootElement;
        Check(input,expected,TicketSupportRules.Report("court",new string('a',1800)));

    }

    [Fact]
    public void UTC009_AboveMaximum()
    {
        var input = JsonDocument.Parse("{\"category\":\"court\",\"content\":\"a × 1801\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<PaymentException>(input,()=>TicketSupportRules.Report("court",new string('a',1801)),400,"Mô tả sự cố từ 10 đến 1800 ký tự.");

    }

    [Fact]
    public void UTC010_UnknownCategory()
    {
        var input = JsonDocument.Parse("{\"category\":\"unknown\",\"content\":\"Court issue details\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<PaymentException>(input,()=>TicketSupportRules.Report("unknown","Court issue details"),400,"Chọn loại sự cố hợp lệ.");

    }

    [Fact]
    public void UTC011_MissingCategory()
    {
        var input = JsonDocument.Parse("{\"category\":null,\"content\":\"Court issue details\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<PaymentException>(input,()=>TicketSupportRules.Report(null,"Court issue details"),400,"Chọn loại sự cố hợp lệ.");

    }

    [Fact]
    public void UTC012_MissingDescription()
    {
        var input = JsonDocument.Parse("{\"category\":\"court\",\"content\":null}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<PaymentException>(input,()=>TicketSupportRules.Report("court",null),400,"Mô tả sự cố từ 10 đến 1800 ký tự.");

    }

    [Fact]
    public void UTC013_WhitespaceDescription()
    {
        var input = JsonDocument.Parse("{\"category\":\"court\",\"content\":\"          \"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<PaymentException>(input,()=>TicketSupportRules.Report("court","          "),400,"Mô tả sự cố từ 10 đến 1800 ký tự.");

    }

    [Fact]
    public void UTC014_TrimBelowMinimum()
    {
        var input = JsonDocument.Parse("{\"category\":\"court\",\"content\":\" 123456789 \"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<PaymentException>(input,()=>TicketSupportRules.Report("court"," 123456789 "),400,"Mô tả sự cố từ 10 đến 1800 ký tự.");

    }

    [Fact]
    public void UTC015_NoImage()
    {
        var input = JsonDocument.Parse("{\"image\":null}").RootElement;
        var expected = JsonDocument.Parse("{\"length\":0,\"type\":null}").RootElement;
        var actual=TicketSupportService.ValidateImage(null);
        Check(input,expected,new {length=actual.Bytes?.Length??0,type=actual.Type});

    }

    [Fact]
    public void UTC016_EmptyImage()
    {
        var input = JsonDocument.Parse("{\"image\":\"\"}").RootElement;
        var expected = JsonDocument.Parse("{\"length\":0,\"type\":null}").RootElement;
        var actual=TicketSupportService.ValidateImage("");
        Check(input,expected,new {length=actual.Bytes?.Length??0,type=actual.Type});

    }

    [Fact]
    public void UTC017_PngImage()
    {
        var input = JsonDocument.Parse("{\"image\":\"Known 1×1 PNG fixture\"}").RootElement;
        var expected = JsonDocument.Parse("{\"length\":68,\"type\":\"image/png\"}").RootElement;
        var actual=TicketSupportService.ValidateImage(Png);
        Check(input,expected,new {length=actual.Bytes!.Length,type=actual.Type});
        Assert.Equal(Convert.FromBase64String(Png),actual.Bytes);

    }

    [Fact]
    public void UTC018_InvalidBase64()
    {
        var input = JsonDocument.Parse("{\"image\":\"not base64\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<PaymentException>(input,()=>TicketSupportService.ValidateImage("not base64"),400,"Dữ liệu ảnh không hợp lệ.");

    }

    [Fact]
    public void UTC019_SvgRejected()
    {
        var input = JsonDocument.Parse("{\"image\":\"PHN2Zz48L3N2Zz4=\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<PaymentException>(input,()=>TicketSupportService.ValidateImage("PHN2Zz48L3N2Zz4="),400,"Chỉ nhận ảnh PNG hoặc JPG. Không nhận SVG hoặc tệp khác.");

    }

    [Fact]
    public void UTC020_TextRejected()
    {
        var input = JsonDocument.Parse("{\"image\":\"aGVsbG8=\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<PaymentException>(input,()=>TicketSupportService.ValidateImage("aGVsbG8="),400,"Chỉ nhận ảnh PNG hoặc JPG. Không nhận SVG hoặc tệp khác.");

    }

    [Fact]
    public void UTC021_AtImageLimit()
    {
        var input = JsonDocument.Parse("{\"decodedBytes\":2097152,\"fixture\":\"PNG signature; not full image decoding\"}").RootElement;
        var expected = JsonDocument.Parse("{\"length\":2097152,\"type\":\"image/png\"}").RootElement;
        var bytes=new byte[2097152];
        new byte[]{137,80,78,71,13,10,26,10}.CopyTo(bytes,0);
        "IHDR"u8.CopyTo(bytes.AsSpan(12));
        var value=Convert.ToBase64String(bytes);
        var actual=TicketSupportService.ValidateImage(value);
        Check(input,expected,new {length=actual.Bytes!.Length,type=actual.Type});

    }

    [Fact]
    public void UTC022_AboveImageLimit()
    {
        var input = JsonDocument.Parse("{\"decodedBytes\":2097153,\"fixture\":\"PNG signature; not full image decoding\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        var bytes=new byte[2097153];
        new byte[]{137,80,78,71,13,10,26,10}.CopyTo(bytes,0);
        "IHDR"u8.CopyTo(bytes.AsSpan(12));
        var value=Convert.ToBase64String(bytes);
        Reject<PaymentException>(input,()=>TicketSupportService.ValidateImage(value),400,"Ảnh tối đa 2 MB.");

    }

    [Fact]
    public void UTC023_EncodedTooLong()
    {
        var input = JsonDocument.Parse("{\"encodedLength\":2800001}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        Reject<PaymentException>(input,()=>TicketSupportService.ValidateImage(new string('A',2800001)),400,"Ảnh tối đa 2 MB.");

    }

    [Fact]
    public async Task UTC024_TrimMessage()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"actor\":7,\"content\":\"  Need help with ticket  \",\"image\":null}").RootElement;
        var expected = JsonDocument.Parse("{\"length\":21,\"saved\":1,\"notifications\":2}").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        var content="  Need help with ticket  ";
        await service.Send(41,7,false,content,null);
        var message=Assert.Single(repo.Messages);
        Check(input,expected,new {length=message.Content.Length,saved=repo.Saved,notifications=repo.Notifications.Count});
        Assert.Equal(content.Trim(),message.Content);
        Assert.Equal(7,message.SenderId);
        Assert.False(message.IsStaff);
        Assert.Equal(FixedClock.Now,message.CreatedAt);
        Assert.Equal(5,repo.RequestedVenue);
        Assert.Equal(new long[]{20,21},repo.Notifications.Select(n=>n.UserId));
        Assert.All(repo.Notifications,n=>{Assert.Equal("web",n.Channel);
        Assert.Equal("unread",n.Status);
        Assert.Equal("ticket_player_message",n.ReferenceType);
        Assert.Equal(41,n.ReferenceId);
        });

    }

    [Fact]
    public async Task UTC025_MessageAtLimit()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"actor\":7,\"content\":\"a × 2000\",\"image\":null}").RootElement;
        var expected = JsonDocument.Parse("{\"length\":2000,\"saved\":1,\"notifications\":2}").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        var content=new string('a',2000);
        await service.Send(41,7,false,content,null);
        var message=Assert.Single(repo.Messages);
        Check(input,expected,new {length=message.Content.Length,saved=repo.Saved,notifications=repo.Notifications.Count});
        Assert.Equal(content.Trim(),message.Content);
        Assert.Equal(7,message.SenderId);
        Assert.False(message.IsStaff);
        Assert.Equal(FixedClock.Now,message.CreatedAt);
        Assert.Equal(5,repo.RequestedVenue);
        Assert.Equal(new long[]{20,21},repo.Notifications.Select(n=>n.UserId));
        Assert.All(repo.Notifications,n=>{Assert.Equal("web",n.Channel);
        Assert.Equal("unread",n.Status);
        Assert.Equal("ticket_player_message",n.ReferenceType);
        Assert.Equal(41,n.ReferenceId);
        });

    }

    [Fact]
    public async Task UTC026_MessageAboveLimit()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"actor\":7,\"content\":\"a × 2001\",\"image\":null}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        var content=new string('a',2001);
        await RejectAsync(input,()=>service.Send(41,7,false,content,null),400,"Nhập tin nhắn tối đa 2000 ký tự hoặc chọn ảnh QR.");
        Assert.Empty(repo.Messages);
        Assert.Empty(repo.Notifications);
        Assert.Equal(0,repo.Saved);

    }

    [Fact]
    public async Task UTC027_EmptyMessage()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"actor\":7,\"content\":\"   \",\"image\":null}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        var content="   ";
        await RejectAsync(input,()=>service.Send(41,7,false,content,null),400,"Nhập tin nhắn tối đa 2000 ký tự hoặc chọn ảnh QR.");
        Assert.Empty(repo.Messages);
        Assert.Empty(repo.Notifications);
        Assert.Equal(0,repo.Saved);

    }

    [Fact]
    public async Task UTC028_ImageOnly()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"actor\":7,\"content\":null,\"image\":\"PNG fixture\"}").RootElement;
        var expected = JsonDocument.Parse("{\"content\":\"\",\"imageType\":\"image/png\",\"saved\":1}").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        await service.Send(41,7,false,null,Png);
        var message=Assert.Single(repo.Messages);
        Check(input,expected,new {content=message.Content,imageType=message.ImageType,saved=repo.Saved});
        Assert.Equal(Convert.FromBase64String(Png),message.ImageData);

    }

    [Fact]
    public async Task UTC029_StaffReply()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"actor\":20,\"staff\":true,\"payer\":7,\"holder\":8}").RootElement;
        var expected = JsonDocument.Parse("{\"notifications\":6,\"saved\":1}").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        await service.Send(41,20,true,"We are checking",null);
        Check(input,expected,new {notifications=repo.Notifications.Count,saved=repo.Saved});
        Assert.True(Assert.Single(repo.Messages).IsStaff);
        Assert.All(repo.Notifications,n=>Assert.Equal("ticket_staff_reply",n.ReferenceType));
        Assert.Equal(repo.Notifications.Count,repo.Notifications.Select(n=>(n.UserId,n.Channel)).Distinct().Count());

    }

    [Fact]
    public async Task UTC030_StaffReplySameRecipient()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"actor\":20,\"staff\":true,\"payer\":7,\"holder\":7}").RootElement;
        var expected = JsonDocument.Parse("{\"notifications\":3,\"saved\":1}").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        repo.Ticket.Player.UserId=7;
        await service.Send(41,20,true,"We are checking",null);
        Check(input,expected,new {notifications=repo.Notifications.Count,saved=repo.Saved});
        Assert.True(Assert.Single(repo.Messages).IsStaff);
        Assert.All(repo.Notifications,n=>Assert.Equal("ticket_staff_reply",n.ReferenceType));
        Assert.Equal(repo.Notifications.Count,repo.Notifications.Select(n=>(n.UserId,n.Channel)).Distinct().Count());

    }

    [Fact]
    public async Task UTC031_AccessDenied()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"actor\":99,\"repositoryAccess\":false}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        repo.Allowed=false;
        await RejectAsync(input,()=>service.Send(41,99,false,"Need help",null),404,"Không tìm thấy vé.");
        Assert.Empty(repo.Messages);
        Assert.Empty(repo.Notifications);
        Assert.Equal(0,repo.Saved);

    }

    [Fact]
    public async Task UTC032_InvalidAttachmentNoWrites()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"image\":\"not base64\"}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        await RejectAsync(input,()=>service.Send(41,7,false,"Need help","not base64"),400,"Dữ liệu ảnh không hợp lệ.");
        Assert.Empty(repo.Messages);
        Assert.Empty(repo.Notifications);
        Assert.Equal(0,repo.Saved);

    }

    [Fact]
    public async Task UTC033_PayerPayout()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"actor\":7,\"payer\":7,\"holder\":8}").RootElement;
        var expected = JsonDocument.Parse("{\"canProvidePayout\":true,\"messages\":[]}").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        Check(input,expected,await service.List(41,7,false));
        Assert.Equal((41L,7L,false),repo.AccessRequest);

    }

    [Fact]
    public async Task UTC034_HolderNoPayout()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"actor\":8,\"payer\":7,\"holder\":8}").RootElement;
        var expected = JsonDocument.Parse("{\"canProvidePayout\":false,\"messages\":[]}").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        Check(input,expected,await service.List(41,8,false));
        Assert.Equal((41L,8L,false),repo.AccessRequest);

    }

    [Fact]
    public async Task UTC035_ReadImage()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"messageId\":3,\"actor\":7}").RootElement;
        var expected = JsonDocument.Parse("{\"length\":68,\"type\":\"image/png\"}").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        repo.ImageMessage=new(){ImageData=Convert.FromBase64String(Png),ImageType="image/png"};
        var actual=await service.Image(41,3,7,false);
        Check(input,expected,new {length=actual.Bytes.Length,type=actual.Type});
        Assert.Equal((41L,3L),repo.ImageRequest);
        Assert.Equal(Convert.FromBase64String(Png),actual.Bytes);

    }

    [Fact]
    public async Task UTC036_MissingImage()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"messageId\":999}").RootElement;
        var expected = JsonDocument.Parse("null").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        await RejectAsync(input,async()=>{await service.Image(41,999,7,false);
        },404,"Không tìm thấy ảnh.");

    }

    [Fact]
    public async Task UTC037_ReportSaved()
    {
        var input = JsonDocument.Parse("{\"ticketId\":41,\"category\":\"court\",\"content\":\"Court is damaged\"}").RootElement;
        var expected = JsonDocument.Parse("{\"content\":\"[Báo cáo sự cố · Sân hỏng]\\nCourt is damaged\",\"saved\":1,\"notifications\":2}").RootElement;
        var repo=new SupportRepo();
        var service=new TicketSupportService(repo,new FixedClock());
        await service.Report(41,7,"court","Court is damaged",null);
        Check(input,expected,new {content=Assert.Single(repo.Messages).Content,saved=repo.Saved,notifications=repo.Notifications.Count});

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

    private const string Png="iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=";
    private sealed class FixedClock : TimeProvider
    {
        public static readonly DateTimeOffset Now = new(2026,11,27,0,0,0,TimeSpan.Zero);
        public override DateTimeOffset GetUtcNow() => Now;
    }
    // The repository supplies authorization decisions. These tests check service behavior,
    // not SQL authorization or actual notification delivery.
    private sealed class SupportRepo : ITicketSupportRepository
    {
        public Ticket Ticket = new() {Id=41,Order=new(){PayerId=7},Player=new(){UserId=8}};
        public bool Allowed=true;
        public int Saved;
        public long RequestedVenue;
        public (long,long,bool) AccessRequest;
        public (long,long) ImageRequest;
        public TicketSupportMessage? ImageMessage;
        public List<TicketSupportMessage> Messages=[];
        public List<Notification> Notifications=[];
        public Task<Ticket?> AccessTicketsAsync(long id,long actor,bool staff) {AccessRequest=(id,actor,staff);return Task.FromResult<Ticket?>(Allowed?Ticket:null);}
        public Task<List<TicketSupportInboxItem>> InboxTicketsListAsync()=>Task.FromResult(new List<TicketSupportInboxItem>());
        public Task<List<TicketSupportMessageItem>> ListTicketSupportMessagesListAsync(long id)=>Task.FromResult(new List<TicketSupportMessageItem>());
        public void AddTicketSupportMessages(TicketSupportMessage value) {value.Id=3;Messages.Add(value);}
        public void AddNotifications(IEnumerable<Notification> value)=>Notifications.AddRange(value);
        public void AddNotifications(Notification value)=>Notifications.Add(value);
        public Task<long> SendSessionsAsync(Ticket ticket)=>Task.FromResult(5L);
        public Task<List<long>> SendUsersListAsync(long venue) {RequestedVenue=venue;return Task.FromResult(new List<long>{20,21});}
        public Task<int> SaveAsync() {Saved++;return Task.FromResult(1);}
        public Task<TicketSupportMessage?> ImageTicketSupportMessagesAsync(long id,long message) {ImageRequest=(id,message);return Task.FromResult(ImageMessage);}
    }
}
