using Microsoft.EntityFrameworkCore;
using TKSC.Application.Services;
using TKSC.Domain.Entities;
using TKSC.Domain.Exceptions;
using TKSC.Infrastructure.Persistence.Contexts;
using TKSC.Infrastructure.Persistence.Repositories;
using Xunit;

namespace TKSC.Api.Tests.IntegrationTests;

public sealed class SecurityTests
{
    private static async Task<Sep490Context> CreateDatabase()
    {
        var db = new Sep490Context(new DbContextOptionsBuilder<Sep490Context>()
            .UseInMemoryDatabase(Guid.NewGuid().ToString()).Options);
        var playerRole = new Role { Id = 1, Code = "Player", Name = "Player" };
        var holder = new User { Id = 1, FullName = "Holder", Email = "holder@example.test", Status = "active", Role = playerRole };
        var payer = new User { Id = 2, FullName = "Payer", Email = "payer@example.test", Status = "active", Role = playerRole };
        var other = new User { Id = 3, FullName = "Other", Email = "other@example.test", Status = "active", Role = playerRole };
        var staff = new User { Id = 4, VenueId = 1, FullName = "Staff", Email = "staff@example.test", Status = "active",
            Role = new Role { Id = 2, Code = "Staff", Name = "Staff" } };
        db.Users.AddRange(holder, payer, other, staff);
        db.Tickets.Add(new Ticket
        {
            Id = 41, Status = "confirmed",
            Player = new Player { Id = 1, User = holder },
            Order = new SocialBookingOrder { Id = 1, Payer = payer, OrderCode = "SOCIAL-41", Status = "paid" },
            Session = new Session
            {
                Id = 22, Status = "Open",
                Court = new Court { Id = 1, Name = "Court", Venue = new Venue { Id = 1, Name = "Venue" } },
                Sport = new Sport { Id = 1, Name = "Badminton", Code = "BM" },
                TimeSlot = new TimeSlot { Id = 1 }
            }
        });
        db.TicketSupportMessages.Add(new TicketSupportMessage
        {
            Id = 1, TicketId = 41, SenderId = 1, ImageData = [1, 2, 3], ImageType = "image/png"
        });
        await db.SaveChangesAsync();
        return db;
    }

    [Theory]
    [InlineData(1, false)]
    [InlineData(2, false)]
    [InlineData(4, true)]
    public async Task ImageAllowsTicketHolderPayerAndStaff(long actor, bool staff)
    {
        await using var db = await CreateDatabase();
        var service = new TicketSupportService(new TicketSupportRepository(db, TimeProvider.System), TimeProvider.System);

        var image = await service.Image(41, 1, actor, staff);

        Assert.Equal(new byte[] { 1, 2, 3 }, image.Bytes);
        Assert.Equal("image/png", image.Type);
    }

    [Fact]
    public async Task ImageRejectsUnrelatedPlayerForExistingImage()
    {
        await using var db = await CreateDatabase();
        var service = new TicketSupportService(new TicketSupportRepository(db, TimeProvider.System), TimeProvider.System);

        var error = await Assert.ThrowsAsync<PaymentException>(() => service.Image(41, 1, 3, false));

        Assert.Equal(404, error.StatusCode);
    }

    [Fact]
    public async Task ImageRejectsMessageWithoutImage()
    {
        await using var db = await CreateDatabase();
        db.TicketSupportMessages.Add(new TicketSupportMessage { Id = 2, TicketId = 41, SenderId = 1 });
        await db.SaveChangesAsync();
        var service = new TicketSupportService(new TicketSupportRepository(db, TimeProvider.System), TimeProvider.System);

        var error = await Assert.ThrowsAsync<PaymentException>(() => service.Image(41, 2, 1, false));

        Assert.Equal(404, error.StatusCode);
    }
}
