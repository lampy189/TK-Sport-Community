package com.tksport.app.data.repository;

import com.tksport.app.data.remote.ApiClient;
import org.json.*;
import java.util.*;

public final class TicketRepository {
    private static final String PAY="/api/v1/commerce/payment/";
    private static final String CARE="/api/ticket-aftercare/";
    private final ApiClient api;
    public TicketRepository(ApiClient api) { this.api=api; }

    public boolean review(long order,String reason) throws Exception {
        String note=reason.trim();
        if(note.length()<10 || note.length()>1000)
            throw new IllegalArgumentException("Mô tả vấn đề từ 10 đến 1.000 ký tự.");
        api.request("POST",PAY+"orders/"+order+"/review",new JSONObject().put("reason",note),null);
        return true;
    }

    public List<JSONObject> tickets() throws Exception {
        JSONArray rows=new JSONArray(api.request("GET",PAY+"tickets",null,null));
        List<JSONObject> list=new ArrayList<>();
        for(int i=0;i<rows.length();i++) list.add(rows.getJSONObject(i));
        return list;
    }

    public JSONObject order(long id,boolean refresh) throws Exception {
        return new JSONObject(api.request(refresh?"POST":"GET",PAY+"orders/"+id+(refresh?"/refresh":""),null,null));
    }

    public String process(long id) throws Exception {
        JSONObject result=new JSONObject(api.request("POST",PAY+"orders/"+id+"/process",null,null));
        if("refresh_required".equalsIgnoreCase(result.optString("status"))) return "";
        String value=result.getString("paymentUrl");
        java.net.URI url=new java.net.URI(value);
        if(!"https".equalsIgnoreCase(url.getScheme())||url.getHost()==null||url.getUserInfo()!=null)
            throw new IllegalArgumentException("Đường dẫn thanh toán không hợp lệ.");
        return value;
    }

    public JSONArray options(long ticket) throws Exception {
        return new JSONArray(api.request("GET",CARE+"tickets/"+ticket+"/alternatives",null,null));
    }

    public enum Action { CANCEL, CHANGE, WITHDRAW, REFUND }

    public boolean submit(Action action,long id,long session) throws Exception {
        if(id<=0) throw new IllegalArgumentException("Thiếu mã yêu cầu.");
        String route;
        JSONObject body=null;
        switch(action) {
            case CANCEL: route=PAY+"tickets/"+id+"/cancel";break;
            case CHANGE:
                if(session<=0) throw new IllegalArgumentException("Chưa chọn buổi chơi.");
                route=CARE+"tickets/"+id+"/change";
                body=new JSONObject().put("sessionId",session);
                break;
            case WITHDRAW: route=CARE+"changes/"+id+"/cancel";break;
            case REFUND: route=CARE+"tickets/"+id+"/refund";break;
            default: throw new IllegalArgumentException();
        }
        api.request("POST",route,body,null);
        return true;
    }
}
