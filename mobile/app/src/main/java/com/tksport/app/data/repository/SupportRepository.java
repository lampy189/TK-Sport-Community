package com.tksport.app.data.repository;

import com.tksport.app.data.remote.ApiClient;
import org.json.*;
import java.util.Arrays;

public final class SupportRepository {
    private final ApiClient api;
    public SupportRepository(ApiClient api){this.api=api;}

    public JSONObject ask(String question,JSONObject context)throws Exception {
        return ask(question,context,false);
    }

    public JSONObject ask(String question,JSONObject context,boolean guest)throws Exception {
        String value=question.trim();
        if(value.length()<2||value.length()>1200)throw new IllegalArgumentException("Câu hỏi cần từ 2 đến 1200 ký tự.");
        JSONObject body=new JSONObject().put("question",value).put("scope","auto");
        if(context!=null)body.put("context",context);
        return new JSONObject(api.request("POST",guest?"/api/chatbot/ask":"/api/player/chatbot/ask",body,null));
    }

    private String path(long ticket) {
        if(ticket<=0)throw new IllegalArgumentException("Thiếu mã vé.");
        return "/api/ticket-aftercare/tickets/"+ticket;
    }

    public JSONArray messages(long ticket)throws Exception {
        return new JSONObject(api.request("GET",path(ticket)+"/messages",null,null)).getJSONArray("messages");
    }

    public boolean send(long ticket,String text,String category,String image)throws Exception {
        String value=text.trim();
        boolean report=category!=null;
        if(report&&(!Arrays.asList("payment","court","flood","refund","other").contains(category)||value.length()<10||value.length()>1800))
            throw new IllegalArgumentException("Chọn loại sự cố và mô tả từ 10 đến 1800 ký tự.");
        if(value.length()>2000||value.isEmpty()&&(image==null||image.isEmpty()))
            throw new IllegalArgumentException("Nhập tin nhắn tối đa 2000 ký tự hoặc chọn ảnh.");
        if(image!=null&&image.length()>2800000)throw new IllegalArgumentException("Ảnh tối đa 2 MB.");
        JSONObject body=new JSONObject().put("content",value).put("category",category).put("imageBase64",image);
        api.request("POST",path(ticket)+(report?"/reports":"/messages"),body,null);
        return true;
    }

    public boolean register(String token)throws Exception {
        if(token.length()<10||token.length()>512)throw new IllegalArgumentException("Mã thiết bị không hợp lệ.");
        api.request("POST","/api/community/fcm-token",new JSONObject().put("fcmToken",token).put("deviceType","Android"),null);
        return true;
    }
}