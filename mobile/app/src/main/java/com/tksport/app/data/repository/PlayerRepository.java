package com.tksport.app.data.repository;

import com.tksport.app.data.remote.ApiClient;
import org.json.*;

public final class PlayerRepository {
    private final ApiClient api;
    public PlayerRepository(ApiClient api){this.api=api;}

    private JSONArray list(String path) throws Exception {
        return new JSONArray(api.request("GET",path,null,null));
    }

    public JSONArray email() throws Exception { return list("/api/notifications/email"); }

    public boolean retry(long id) throws Exception {
        api.request("POST","/api/notifications/email/"+id+"/retry",null,null);
        return true;
    }

    public JSONObject profile(long id) throws Exception {
        return new JSONObject(api.request("GET","/api/profile/players/"+id,null,null));
    }

    public JSONArray featured() throws Exception { return list("/api/sessions"); }

    public JSONArray slots() throws Exception { return list("/api/sessions/time-slots"); }

    public JSONArray week(String first,String last) throws Exception {
        return list("/api/sessions?fromDate="+first+"&toDate="+last);
    }

    public JSONArray offers(long session) throws Exception {
        return list("/api/late-entry"+(session>0?"?sessionId="+session:""));
    }

    public long hold(long session,long revision,int count) throws Exception {
        JSONObject body=new JSONObject().put("expectedRevision",revision).put("quantity",count);
        JSONObject result=new JSONObject(api.request("POST","/api/late-entry/"+session+"/holds",body,null));
        long order=result.getLong("orderId");
        if(order<=0)throw new IllegalStateException("Không nhận được mã đơn. Hãy kiểm tra Vé của tôi.");
        return order;
    }
}
