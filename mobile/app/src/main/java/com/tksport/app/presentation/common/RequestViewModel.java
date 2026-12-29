package com.tksport.app.presentation.common;
import androidx.lifecycle.*;
import com.tksport.app.domain.repository.SportRepository;
import com.tksport.app.domain.repository.ApiException;
import java.net.*;
import java.util.concurrent.*;
public class RequestViewModel extends ViewModel {
    public static final class State {
        public final String action,error;public final Object value;public final boolean busy,unauthorized;
        public State(String action,Object value,String error,boolean busy,boolean unauthorized){this.action=action;this.value=value;this.error=error;this.busy=busy;this.unauthorized=unauthorized;}
    }
    public final MutableLiveData<State> state=new MutableLiveData<>();
    public final SportRepository repository;
    private final ExecutorService io;
    private volatile boolean active=true;
    public final java.util.Map<String,Object> cache=new java.util.concurrent.ConcurrentHashMap<>();
    public RequestViewModel(SportRepository repository,ExecutorService io){this.repository=repository;this.io=io;}
    public void run(String action,Callable<?> task){
        State current=state.getValue();if(current!=null&&current.busy)return;
        state.setValue(new State(action,null,null,true,false));
        io.execute(()->{try{Object result=task.call();if(result!=null && (action.equals("home")||action.equals("centers")))cache.put(action,result);if(active)state.postValue(new State(action,result,null,false,false));}
        catch(Exception e){String message=e instanceof javax.net.ssl.SSLException?"Không xác minh được chứng chỉ HTTPS. Chạy lại tools/connect-emulator.ps1 rồi build và cài lại bản debug.":e instanceof SocketTimeoutException?"Kết nối quá chậm. Hãy thử lại.":e instanceof ConnectException||e instanceof UnknownHostException?(com.tksport.app.data.remote.ApiClient.emulatorBackend()?!com.tksport.app.data.remote.ApiClient.directRoute()?"Hãy cấp quyền mạng cục bộ cho TK Sport hoặc chạy tools/connect-emulator.ps1 rồi bấm Tải lại.":"Không kết nối được máy chủ. Hãy bật backend HTTPS cổng 7207 trên máy tính rồi bấm Tải lại.":"Không kết nối được API. Kiểm tra backend và mạng."):e.getMessage();
            if(active)state.postValue(new State(action,null,message==null?"Không thể tải dữ liệu.":message,false,e instanceof ApiException&&((ApiException)e).status==401));}});
    }
    public void consume(){state.setValue(null);}
    @Override protected void onCleared(){active=false;}
    public static class Factory implements ViewModelProvider.Factory {
        private final SportRepository repository;private final ExecutorService io;
        public Factory(SportRepository r,ExecutorService io){repository=r;this.io=io;}
        @Override public <T extends ViewModel>T create(Class<T> type){return type.cast(new RequestViewModel(repository,io));}
    }
}
