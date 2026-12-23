package com.tksport.app.data.repository;

import com.tksport.app.data.remote.ApiClient;
import org.json.*;
import java.net.URLEncoder;

public final class CommunityRepository {
    private static final String ROOT="/api/community/";
    private static final String INV="/api/invitations";
    private final ApiClient api;
    public CommunityRepository(ApiClient api){this.api=api;}
    private JSONArray list(String path)throws Exception{
        return new JSONArray(api.request("GET",path,null,null));
    }
    private boolean write(String path,JSONObject data)throws Exception{
        api.request("POST",path,data,null);
        return true;
    }
    public JSONArray members(String query)throws Exception{
        return list(ROOT+"members?limit=50&query="+URLEncoder.encode(query.trim(),"UTF-8"));
    }
    public JSONArray suggestions()throws Exception{return list(ROOT+"friends/suggestions");}
    public JSONArray friends()throws Exception{return list(ROOT+"friends");}
    public JSONArray requests()throws Exception{return list(ROOT+"friends/requests");}
    public boolean connect(long player)throws Exception{
        return write(ROOT+"friends/request",new JSONObject().put("targetPlayerId",player));
    }
    public boolean respond(long friendship,boolean accept)throws Exception{
        return write(ROOT+"friends/"+friendship+"/respond",new JSONObject().put("accept",accept));
    }
    public boolean remove(long player)throws Exception{
        api.request("DELETE",ROOT+"friends/"+player,null,null);
        return true;
    }
    public JSONArray messages(long player)throws Exception{return list(ROOT+"messages/"+player+"?limit=100");}
    public boolean read(long player)throws Exception{return write(ROOT+"messages/"+player+"/read",null);}
    public boolean send(long player,String value)throws Exception{
        String text=value.trim();
        if(text.isEmpty()||text.length()>2000)throw new IllegalArgumentException("Nhập từ 1 đến 2000 ký tự.");
        return write(ROOT+"messages",new JSONObject().put("recipientPlayerId",player).put("content",text));
    }
    public JSONObject invitations()throws Exception{
        JSONObject me=new JSONObject(api.request("GET","/api/auth/me",null,null));
        return new JSONObject().put("user",me.getLong("id")).put("center",me.optLong("selectedVenueId")).put("items",list(INV));
    }
    public JSONArray eligible(long player)throws Exception {
        JSONArray ids=list(INV+"/friends/"+player+"/eligible-sessions");
        java.util.Set<Long> allowed=new java.util.HashSet<>();
        for(int i=0;i<ids.length();i++)allowed.add(ids.getLong(i));
        JSONArray result=new JSONArray();
        if(allowed.isEmpty())return result;
        JSONArray sessions=list("/api/sessions?sessionType=Social");
        for(int i=0;i<sessions.length();i++) {
            JSONObject session=sessions.getJSONObject(i);
            if(allowed.contains(session.getLong("id")))result.put(session);
        }
        return result;
    }
    public JSONArray candidates(long session)throws Exception{return list(INV+"/sessions/"+session+"/candidates");}
    public boolean invite(long session,long player,boolean pay)throws Exception{
        return invite(session,player,pay,null);
    }

    public boolean invite(long session,long player,boolean pay,JSONObject share)throws Exception{
        JSONObject data=new JSONObject().put("friendPlayerId",player).put("paymentChoice",pay?"inviter":"separate");
        String response=api.request("POST",INV+"/sessions/"+session,data,null);
        JSONObject result=response.isEmpty()?new JSONObject():new JSONObject(response);
        if(result.optBoolean("existing"))return false;
        if(share!=null){
            JSONObject card=new JSONObject().put("id",session).put("invitationId",result.opt("id"))
                .put("sport",share.optString("sportName")).put("court",share.optString("courtName"))
                .put("venue",share.optString("venueName")).put("date",share.optString("sessionDate"))
                .put("time",share.optString("timeLabel")).put("band",share.isNull("band")?"":share.optString("band"))
                .put("price",share.optLong("priceVnd"));
            try{send(player,"Mình mời bạn cùng ra sân! [TKSC_SESSION:"+card+"]");}
            catch(Exception e){throw new IllegalStateException("Đã gửi lời mời, nhưng chưa gửi được thẻ trong chat. Kiểm tra Lời mời đã gửi.",e);}
        }
        return true;
    }
    public boolean reply(long invitation,boolean accept)throws Exception{
        return write(INV+"/"+invitation+"/reply",new JSONObject().put("accept",accept));
    }
    public JSONObject notifications()throws Exception{
        return new JSONObject(api.request("GET","/api/notifications",null,null));
    }
    public boolean mark(long id)throws Exception{
        return write("/api/notifications/"+(id==0?"read-all":id+"/read"),null);
    }
}
