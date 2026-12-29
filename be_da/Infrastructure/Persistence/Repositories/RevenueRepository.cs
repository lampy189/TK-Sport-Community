using Microsoft.Data.SqlClient;
using be_da.Infrastructure.Persistence;
using be_da.Application.DTOs;
using be_da.Application.Interfaces.Repositories;

namespace be_da.Infrastructure.Persistence.Repositories;
public sealed class RevenueRepository(IConfiguration configuration, be_da.Application.Interfaces.External.IDataAccessContext? dataScope = null) : IRevenueRepository
{
    // Receipts remain available for reconciliation. Goods sales use the date of physical handover.
    internal const string ReportingEntriesSql = """
        WITH reporting_entries AS (
            SELECT e.venue_id,e.entry_type,e.amount_vnd,e.payment_id,
              CASE WHEN e.entry_type <> 'goods_receipt' THEN e.recognized_at
                   WHEN delivery.handed_over_at IS NOT NULL THEN delivery.handed_over_at
                   WHEN o.handover_state IN ('Delivered','Received') THEN e.recognized_at
              END recognized_at
            FROM dbo.revenue_entries e
            LEFT JOIN dbo.payments p ON p.id=e.payment_id AND e.entry_type='goods_receipt'
            LEFT JOIN dbo.orders o ON o.id=p.goods_order_id
            OUTER APPLY (
                SELECT MIN(m.created_at) handed_over_at FROM dbo.stock_movements m
                WHERE m.reference_type='GoodsOrder' AND m.reference_id=o.id AND m.movement_type='SaleOut'
            ) delivery
        )
        """;

    public async Task<RevenueSnapshot?> ReadAsync(DateOnly from, DateOnly to, long? venueId, CancellationToken ct)
    {
        await using var connection = new SqlConnection(configuration.GetConnectionString("Sep490"));
        await SportCenterConnection.OpenAsync(connection, ct, dataScope);
        var assigned = CenterAccess.PersonnelVenue(dataScope);
        if (assigned.HasValue && venueId.HasValue && venueId != assigned) return null;
        venueId = assigned ?? venueId;
        if (venueId.HasValue)
        {
            await using var exists = new SqlCommand("SELECT COUNT(*) FROM dbo.venues WHERE id=@venue", connection);
            exists.Parameters.AddWithValue("@venue", venueId.Value);
            if ((int)(await exists.ExecuteScalarAsync(ct))! == 0)
                return null;
        }

        await using var command = new SqlCommand(ReportingEntriesSql + "\n" + """
            , receipts AS (
                SELECT e.venue_id, CONVERT(date,SWITCHOFFSET(e.recognized_at,'+07:00')) business_day,
                    e.entry_type, CONVERT(bigint,e.amount_vnd) amount,
                    CASE WHEN e.entry_type='goods_receipt' AND g.order_code LIKE 'ORD-V8-%'
                            THEN COALESCE(goods.net, (CONVERT(bigint,e.amount_vnd)*100+54)/108)
                         WHEN e.entry_type='social_receipt' AND b.order_code LIKE '%-V8-%'
                            THEN CASE WHEN tickets.gross=e.amount_vnd THEN tickets.net
                                      ELSE (CONVERT(bigint,e.amount_vnd)*100+54)/108 END
                    END taxable
                FROM reporting_entries e
                LEFT JOIN dbo.payments p ON p.id=e.payment_id
                LEFT JOIN dbo.orders g ON g.id=p.goods_order_id
                LEFT JOIN dbo.social_booking_orders b ON b.id=p.order_id
                OUTER APPLY (
                    SELECT SUM(((CONVERT(bigint,i.unit_price_vnd)*100+54)/108)*i.quantity) net
                    FROM dbo.order_items i WHERE i.order_id=g.id
                ) goods
                OUTER APPLY (
                    SELECT SUM((CONVERT(bigint,t.amount_vnd)*100+54)/108) net, SUM(CONVERT(bigint,t.amount_vnd)) gross
                    FROM dbo.tickets t WHERE t.order_id=b.id AND LOWER(t.status) NOT IN ('cancelled','expired')
                ) tickets
                WHERE e.recognized_at>=@start AND e.recognized_at<@end
                  AND (@venue IS NULL OR e.venue_id=@venue)
            ), activity AS (
                SELECT venue_id,business_day,
                    CASE WHEN entry_type='social_receipt' THEN amount ELSE 0 END social,
                    CASE WHEN entry_type='goods_receipt' THEN amount ELSE 0 END goods,
                    CASE WHEN entry_type='refund' THEN amount ELSE 0 END refunds,
                    COALESCE(taxable,0) taxable, COALESCE(amount-taxable,0) vat,
                    CONVERT(bigint,0) booked, CONVERT(bigint,0) slots
                FROM receipts
                UNION ALL
                SELECT c.venue_id,s.session_date,0,0,0,0,0,
                    CASE WHEN EXISTS (SELECT 1 FROM dbo.tickets t WHERE t.session_id=s.id
                        AND LOWER(t.status) IN ('valid','paid','confirmed','checkedin','used','noshow')) THEN 1 ELSE 0 END,1
                FROM dbo.sessions s JOIN dbo.courts c ON c.id=s.court_id
                WHERE s.session_date>=@from AND s.session_date<=@to AND (@venue IS NULL OR c.venue_id=@venue)
                  AND LOWER(s.status) NOT IN ('cancelled','canceled','draft','suspended','rejected','pending')
            )
            SELECT v.id,v.name,a.business_day,SUM(a.social),SUM(a.goods),SUM(a.refunds),
                SUM(a.taxable),SUM(a.vat),SUM(a.booked),SUM(a.slots)
            FROM dbo.venues v LEFT JOIN activity a ON a.venue_id=v.id
            WHERE @venue IS NULL OR v.id=@venue
            GROUP BY v.id,v.name,a.business_day ORDER BY v.id,a.business_day;
            SELECT COUNT_BIG(*) FROM dbo.payments p WHERE LOWER(p.status)='paid'
            AND NOT EXISTS(SELECT 1 FROM dbo.revenue_entries e WHERE e.payment_id=p.id AND e.refund_id IS NULL)
            AND (@venue IS NULL OR EXISTS(SELECT 1 FROM dbo.orders o WHERE o.id=p.goods_order_id AND o.venue_id=@venue)
             OR EXISTS(SELECT 1 FROM dbo.tickets t JOIN dbo.sessions s ON s.id=t.session_id JOIN dbo.courts c ON c.id=s.court_id WHERE t.order_id=p.order_id AND c.venue_id=@venue));
            """, connection);
        command.Parameters.AddWithValue("@start", new DateTimeOffset(from.ToDateTime(TimeOnly.MinValue), TimeSpan.FromHours(7)));
        command.Parameters.AddWithValue("@end", new DateTimeOffset(to.AddDays(1).ToDateTime(TimeOnly.MinValue), TimeSpan.FromHours(7)));
        command.Parameters.Add("@venue", System.Data.SqlDbType.BigInt).Value = (object? )venueId ?? DBNull.Value;
        command.Parameters.Add("@from", System.Data.SqlDbType.Date).Value = from.ToDateTime(TimeOnly.MinValue);
        command.Parameters.Add("@to", System.Data.SqlDbType.Date).Value = to.ToDateTime(TimeOnly.MinValue);
        var byVenue = new Dictionary<(long Id, string Name), List<RevenueDay>>();
        await using var reader = await command.ExecuteReaderAsync(ct);
        while (await reader.ReadAsync(ct))
        {
            var key = (reader.GetInt64(0), reader.GetString(1));
            if (!byVenue.TryGetValue(key, out var list)) byVenue[key] = list = [];
            if (reader.IsDBNull(2)) continue;
            list.Add(new(DateOnly.FromDateTime(reader.GetDateTime(2)), reader.GetInt64(3), reader.GetInt64(4),
                reader.GetInt64(5), reader.GetInt64(6), reader.GetInt64(7), reader.GetInt64(8), reader.GetInt64(9)));
        }

        await reader.NextResultAsync(ct);
        await reader.ReadAsync(ct);
        var unposted = reader.GetInt64(0);
        var rows = byVenue.Values.SelectMany(list => list).GroupBy(row => row.Date).ToDictionary(group => group.Key, group =>
        {
            var t = RevenueFigures.Sum(group);
            return new RevenueDay(group.Key, t.Social, t.Goods, t.Refunds, t.Taxable, t.Vat, t.BookedSlots, t.TotalSlots);
        });
        return new(rows, unposted)
        {
            Centers = byVenue.Select(pair => new VenueRevenue(pair.Key.Id, pair.Key.Name, RevenueFigures.Sum(pair.Value))).ToArray()
        };
    }
}
