using be_da.Application.Validators;
using be_da.Application.DTOs;
using be_da.Application.Interfaces.Repositories;
using be_da.Application.Interfaces.Services;

namespace be_da.Application.Services;

public sealed class ProductImageService(IProductImageStore images) : IProductImageService
{
    public Task<ProductImage?> ReadAsync(long productId, long? buyerId, CancellationToken ct)
        => images.ReadAsync(productId, buyerId, ct);

    public Task<ProductImageResult> UploadAsync(long productId, byte[] bytes, CancellationToken ct)
    {
        var contentType = ImageUploadRules.DetectContentType(bytes);
        return contentType is null
            ? Task.FromResult(ProductImageResult.Invalid)
            : images.SetAsync(productId, new ProductImage(bytes, contentType), ct);
    }

    public Task<ProductImageResult> RestoreAsync(long productId, CancellationToken ct)
        => images.SetAsync(productId, null, ct);
}
