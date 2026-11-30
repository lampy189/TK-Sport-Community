SET XACT_ABORT ON;
BEGIN TRANSACTION;

IF OBJECT_ID(N'dbo.stock_count_images', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.stock_count_images
    (
        count_id BIGINT NOT NULL CONSTRAINT PK_stock_count_images PRIMARY KEY
            CONSTRAINT FK_stock_count_images_count REFERENCES dbo.stock_counts(id) ON DELETE CASCADE,
        image_data VARBINARY(MAX) NOT NULL
            CONSTRAINT CK_stock_count_images_size CHECK (DATALENGTH(image_data) BETWEEN 1 AND 2097152),
        content_type VARCHAR(20) NOT NULL
            CONSTRAINT CK_stock_count_images_type CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp'))
    );
END;

COMMIT TRANSACTION;
