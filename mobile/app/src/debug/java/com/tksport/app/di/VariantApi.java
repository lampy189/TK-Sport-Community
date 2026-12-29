package com.tksport.app.di;

import com.tksport.app.data.remote.ApiClient;
import org.json.JSONObject;
import java.util.function.Consumer;

/** Only instrumentation in the debug process can supply an in-memory backend. */
public final class VariantApi extends ApiClient {
    public static volatile ApiClient fixture;

    @Override public String request(String method,String path,JSONObject body,String key)throws Exception {
        ApiClient client=fixture;
        return client==null?super.request(method,path,body,key):client.request(method,path,body,key);
    }
    @Override public String putLateEntry(long session,boolean paused)throws Exception{
        ApiClient client=fixture;
        return client==null?super.putLateEntry(session,paused):client.putLateEntry(session,paused);
    }
    @Override public String putProductImage(long product,String type,byte[] bytes)throws Exception{
        ApiClient client=fixture;
        return client==null?super.putProductImage(product,type,bytes):client.putProductImage(product,type,bytes);
    }
    @Override public void watchNotifications(Consumer<JSONObject> receive)throws Exception {
        ApiClient client=fixture;
        if(client==null)super.watchNotifications(receive);
        else receive.accept(new JSONObject(client.request("GET","/api/notifications",null,null)));
    }
    @Override public byte[] image(long id)throws Exception {
        return fixture==null?super.image(id):new byte[0];
    }
}