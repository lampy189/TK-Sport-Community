-- Add only missing columns from db1811.sql; no data import or new tables.
USE [Sep490];
GO
SET XACT_ABORT ON;
BEGIN TRANSACTION;
IF COL_LENGTH(N'dbo.stock_counts', N'status') IS NULL
    ALTER TABLE dbo.stock_counts ADD status VARCHAR(20) NOT NULL CONSTRAINT DF_stock_counts_status DEFAULT 'Pending';
IF COL_LENGTH(N'dbo.stock_counts', N'reason') IS NULL
    ALTER TABLE dbo.stock_counts ADD reason NVARCHAR(500) NULL;
IF COL_LENGTH(N'dbo.stock_counts', N'evidence') IS NULL
    ALTER TABLE dbo.stock_counts ADD evidence NVARCHAR(500) NULL;
IF COL_LENGTH(N'dbo.stock_counts', N'entered_unit') IS NULL
    ALTER TABLE dbo.stock_counts ADD entered_unit NVARCHAR(50) NULL;
IF COL_LENGTH(N'dbo.stock_counts', N'entered_quantity') IS NULL
    ALTER TABLE dbo.stock_counts ADD entered_quantity INT NULL;
IF COL_LENGTH(N'dbo.stock_counts', N'stock_version') IS NULL
    ALTER TABLE dbo.stock_counts ADD stock_version BIGINT NULL;
IF COL_LENGTH(N'dbo.stock_counts', N'counted_at') IS NULL
    ALTER TABLE dbo.stock_counts ADD counted_at DATETIMEOFFSET(0) NULL CONSTRAINT DF_stock_counts_counted_at DEFAULT SYSDATETIMEOFFSET();
IF COL_LENGTH(N'dbo.stock_counts', N'decided_at') IS NULL
    ALTER TABLE dbo.stock_counts ADD decided_at DATETIMEOFFSET(0) NULL;
IF COL_LENGTH(N'dbo.stock_counts', N'decision_note') IS NULL
    ALTER TABLE dbo.stock_counts ADD decision_note NVARCHAR(500) NULL;
IF COL_LENGTH(N'dbo.stock_counts', N'applied_movement_id') IS NULL
    ALTER TABLE dbo.stock_counts ADD applied_movement_id BIGINT NULL;
COMMIT;
GO
