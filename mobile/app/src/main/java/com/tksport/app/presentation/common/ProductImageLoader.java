package com.tksport.app.presentation.common;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import com.tksport.app.domain.repository.SportRepository;
import java.lang.ref.WeakReference;
import java.util.concurrent.ExecutorService;

/** Screen-scoped image loader. Missing images keep the XML placeholder. */
public final class ProductImageLoader {
    private final SportRepository repository;
    private final ExecutorService executor;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean closed;
    private final LruCache<Long, Bitmap> cache = new LruCache<Long, Bitmap>(4 * 1024 * 1024) {
        @Override protected int sizeOf(Long key, Bitmap value) { return value.getByteCount(); }
    };

    public ProductImageLoader(SportRepository repository, ExecutorService executor) {
        this.repository = repository;
        this.executor = executor;
    }

    public void load(long id, String description, ImageView view) {
        String name = description == null ? "" : description.toLowerCase(java.util.Locale.ROOT);
        if (name.contains("bóng") && name.contains("pickle")) {
            view.setImageResource(com.tksport.app.R.drawable.illustration_ball);
        } else if (name.startsWith("vợt ")) {
            view.setImageResource(com.tksport.app.R.drawable.illustration_racket);
        } else {
            view.setImageResource(com.tksport.app.R.drawable.ic_nav_shop);
        }
        view.setContentDescription(description);
        Bitmap cached = cache.get(id);
        if (cached != null) { view.setImageBitmap(cached); return; }
        WeakReference<ImageView> target = new WeakReference<>(view);
        executor.execute(() -> {
            if (closed) return;
            try {
                byte[] bytes = repository.productImage(id);
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                if (options.outWidth <= 0 || options.outHeight <= 0) return;
                options.inSampleSize = Math.max(1, Math.max(options.outWidth, options.outHeight) / 800);
                options.inJustDecodeBounds = false;
                Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                if (bitmap == null || closed) return;
                cache.put(id, bitmap);
                main.post(() -> {
                    ImageView image = target.get();
                    if (!closed && image != null && image.isAttachedToWindow()) image.setImageBitmap(bitmap);
                });
            } catch (Exception ignored) {
                // A missing/private/unavailable image must not prevent catalog browsing.
            }
        });
    }

    public void close() {
        closed = true;
        cache.evictAll();
        main.removeCallbacksAndMessages(null);
    }
}
