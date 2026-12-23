package com.tksport.app.di;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.data.repository.ApiSportRepository;
import java.util.concurrent.*;
public final class AppContainer {
    public static final ApiClient API = new VariantApi();
    public static final ApiSportRepository REPOSITORY = new ApiSportRepository(API);
    public static final ExecutorService IO = Executors.newSingleThreadExecutor();
    public static final ExecutorService IMAGES = Executors.newFixedThreadPool(2);
    private AppContainer() {}
}
