SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
SET ANSI_WARNINGS ON;
SET ARITHABORT ON;
GO
-- Local dashboard fixture. sqlcmd -v Action=seed or Action=undo.
SET NOCOUNT ON;
SET XACT_ABORT ON;
IF DB_NAME() <> 'Sep490' OR SERVERPROPERTY('MachineName') <> HOST_NAME()
    THROW 51000,'Local Sep490 only.',1;
DECLARE @action varchar(10)='$(Action)', @tag varchar(25)='RVT261229-';
IF @action NOT IN ('seed','undo') THROW 51001,'Choose seed or undo.',1;
BEGIN TRAN;
DECLARE @lock int;
EXEC @lock=sys.sp_getapplock @Resource='RVT261229',@LockMode='Exclusive',@LockOwner='Transaction';
IF @lock<0 THROW 51002,'Fixture busy.',1;
IF @action='undo'
BEGIN
    SELECT p.id,p.order_id,p.goods_order_id INTO #batch FROM dbo.payments p
    JOIN dbo.revenue_entries e ON e.payment_id=p.id AND e.note='RVT261229-'
    LEFT JOIN dbo.orders g ON g.id=p.goods_order_id
    LEFT JOIN dbo.social_booking_orders b ON b.id=p.order_id
    WHERE p.reference_code LIKE 'RVT261229-%'
      AND (g.order_code=CONCAT('ORD-V8-',p.reference_code) OR b.order_code=CONCAT('SBO-V8-',p.reference_code));
    DELETE f FROM dbo.ticket_funding f JOIN #batch x ON x.id=f.payment_id;
    DELETE e FROM dbo.revenue_entries e JOIN #batch x ON x.id=e.payment_id WHERE e.note=@tag;
    DELETE p FROM dbo.payments p JOIN #batch x ON p.id=x.id;
    DELETE t FROM dbo.tickets t JOIN #batch x ON t.order_id=x.order_id WHERE t.ticket_code LIKE 'TKT-RVT261229-%';
    DELETE b FROM dbo.social_booking_orders b JOIN #batch x ON b.id=x.order_id;
    DELETE i FROM dbo.order_items i JOIN #batch x ON i.order_id=x.goods_order_id;
    DELETE g FROM dbo.orders g JOIN #batch x ON g.id=x.goods_order_id;
    DELETE pl FROM dbo.players pl JOIN dbo.users u ON u.id=pl.user_id
    WHERE u.email='rvt261229-player@example.invalid' AND u.full_name='RVT261229-player' AND EXISTS(SELECT 1 FROM #batch);
    IF EXISTS(SELECT 1 FROM #batch)
      DELETE FROM dbo.users WHERE email IN ('rvt261229-player@example.invalid','rvt261229-1@example.invalid','rvt261229-11@example.invalid')
        AND status='Inactive' AND password_hash IS NULL AND google_subject IS NULL AND full_name LIKE 'RVT261229-%';
    COMMIT;
    RETURN;
END;
IF EXISTS(SELECT 1 FROM dbo.payments WHERE reference_code LIKE 'RVT261229-%')
 OR EXISTS(SELECT 1 FROM dbo.users WHERE email LIKE 'rvt261229-%@example.invalid')
 THROW 51003,'Fixture already present.',1;
INSERT dbo.users(role_id,email,full_name,status,deleted_at,venue_id)
SELECT r.id,CONCAT('rvt261229-',v.suffix,'@example.invalid'),CONCAT(@tag,v.suffix),'Inactive',SYSDATETIMEOFFSET(),v.venue
FROM (VALUES ('Player','player',NULL),('Staff','1',1),('Staff','11',11)) v(role,suffix,venue)
JOIN dbo.roles r ON r.code=v.role;
IF @@ROWCOUNT<>3 THROW 51004,'Missing roles.',1;
DECLARE @player bigint=(SELECT id FROM dbo.users WHERE email='rvt261229-player@example.invalid');
INSERT dbo.players(user_id) VALUES(@player);
DECLARE @playerProfile bigint=SCOPE_IDENTITY();
-- Only finished, empty slots. One receipt per occupied court slot.
WITH available AS (
 SELECT s.id,c.venue_id,s.session_date,s.price_vnd,
   ROW_NUMBER() OVER(PARTITION BY c.venue_id,s.session_date ORDER BY ts.start_time,s.id) n,
   COUNT(*) OVER(PARTITION BY c.venue_id,s.session_date) slots
 FROM dbo.sessions s JOIN dbo.courts c ON c.id=s.court_id JOIN dbo.time_slots ts ON ts.id=s.time_slot_id
 WHERE c.venue_id IN (1,11) AND s.session_date BETWEEN '20261130' AND '20261229'
 AND s.status='Published' AND s.price_vnd>0
 AND (s.session_date<CONVERT(date,GETDATE()) OR (s.session_date=CONVERT(date,GETDATE()) AND ts.end_time<CONVERT(time,GETDATE())))
 AND NOT EXISTS(SELECT 1 FROM dbo.tickets t WHERE t.session_id=s.id)
)
SELECT id,venue_id,session_date,price_vnd*108/100 amount,CONCAT(@tag,'S-',id) ref
INTO #slots FROM available
WHERE n<=slots*(35+((DAY(session_date)*13+venue_id*7)%47))/100;
INSERT dbo.social_booking_orders(order_code,payer_id,total_amount,status)
SELECT CONCAT('SBO-V8-',ref),@player,amount,'paid' FROM #slots;
INSERT dbo.tickets(order_id,session_id,player_id,ticket_code,status,amount_vnd)
SELECT b.id,s.id,@playerProfile,CONCAT('TKT-',s.ref),'checkedin',s.amount FROM #slots s
JOIN dbo.social_booking_orders b ON b.order_code=CONCAT('SBO-V8-',s.ref);
SELECT DISTINCT s.venue_id,s.session_date,CONCAT(@tag,'G-',s.venue_id,'-',CONVERT(char(8),s.session_date,112)) ref,
 p.id product,p.unit_price_vnd*108/100 price,2+(DAY(s.session_date)*7+s.venue_id)%9 qty,u.id staff
INTO #goods FROM #slots s JOIN dbo.users u ON u.venue_id=s.venue_id AND u.full_name=CONCAT(@tag,s.venue_id)
CROSS APPLY(SELECT TOP(1) id,unit_price_vnd FROM dbo.products WHERE venue_id=s.venue_id AND unit_price_vnd>0 ORDER BY id) p;
IF (SELECT COUNT(*) FROM #goods)<>60 THROW 51005,'Expected 30 days in both venues.',1;
INSERT dbo.orders(order_code,staff_id,customer_name,total_amount,status,payment_state,handover_state,venue_id)
SELECT CONCAT('ORD-V8-',ref),staff,'RVT261229-TEST',price*qty,'Invoiced','Paid','Delivered',venue_id FROM #goods;
INSERT dbo.order_items(order_id,product_id,quantity,unit_price_vnd,subtotal_vnd)
SELECT o.id,g.product,g.qty,g.price,g.price*g.qty FROM #goods g JOIN dbo.orders o ON o.order_code=CONCAT('ORD-V8-',g.ref);
-- Existing trigger posts entries. No bank callbacks or live inventory movements.
INSERT dbo.payments(order_id,goods_order_id,payer_id,amount_vnd,method,status,reference_code,confirmed_by)
SELECT b.id,NULL,@player,s.amount,'cash','paid',s.ref,g.staff FROM #slots s
JOIN #goods g ON g.venue_id=s.venue_id AND g.session_date=s.session_date
JOIN dbo.social_booking_orders b ON b.order_code=CONCAT('SBO-V8-',s.ref)
UNION ALL
SELECT NULL,o.id,NULL,o.total_amount,'cash','paid',g.ref,g.staff FROM #goods g JOIN dbo.orders o ON o.order_code=CONCAT('ORD-V8-',g.ref);
INSERT dbo.ticket_funding(ticket_id,payment_id,amount_vnd)
SELECT t.id,p.id,p.amount_vnd FROM dbo.payments p JOIN dbo.tickets t ON t.order_id=p.order_id WHERE p.reference_code LIKE 'RVT261229-S-%';
UPDATE e SET recognized_at=TODATETIMEOFFSET(DATEADD(hour,8,CONVERT(datetime2,x.session_date)),420),note=@tag
FROM dbo.revenue_entries e JOIN dbo.payments p ON p.id=e.payment_id
JOIN (SELECT ref,session_date FROM #slots UNION ALL SELECT ref,session_date FROM #goods) x ON x.ref=p.reference_code;
IF @@ROWCOUNT<>(SELECT COUNT(*) FROM #slots)+60 THROW 51006,'Missing ledger entries.',1;
SELECT venue_id,entry_type,COUNT(*) receipts,SUM(amount_vnd) gross FROM dbo.revenue_entries WHERE note=@tag GROUP BY venue_id,entry_type;
COMMIT;
