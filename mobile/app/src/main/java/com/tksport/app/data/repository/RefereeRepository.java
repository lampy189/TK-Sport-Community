package com.tksport.app.data.repository;

import com.tksport.app.di.AppContainer;
import org.json.*;

public final class RefereeRepository {
    public static final String SKILL="/api/v1/skill/", REVIEWS="/api/v1/skill-reviews/",
        STOCK="/api/stock/referee-supplies", CHECK="/api/v1/commerce/payment/check-in/",
        ASSIGNED="/api/v1/referee/sessions";

    public static JSONObject body(Object... pairs){
        JSONObject o=new JSONObject();
        try{
            for(int i=0;i<pairs.length;i+=2)o.put((String)pairs[i],pairs[i+1]==null?JSONObject.NULL:pairs[i+1]);
        }catch(JSONException e){throw new IllegalArgumentException(e);}
        return o;
    }
    public static JSONObject read(String path)throws Exception{
        return new JSONObject(AppContainer.API.request("GET",path,null,null));
    }
    public static JSONArray list(String path)throws Exception{
        return new JSONArray(AppContainer.API.request("GET",path,null,null));
    }
    public static JSONObject send(String path,JSONObject data)throws Exception{
        return new JSONObject(AppContainer.API.request("POST",path,data,null));
    }
    public static boolean change(String path,JSONObject data)throws Exception{
        AppContainer.API.request("POST",path,data,null);
        return true;
    }
    public static JSONObject save(JSONObject form,int score,String comment)throws Exception{
        return new JSONObject(AppContainer.API.request("PUT",SKILL+"assessments/"+form.getLong("id"),
            body("revision",form.getLong("revision"),"overallScore",score,"comment",comment),null));
    }
    public static JSONObject publish(JSONObject saved,JSONObject previous)throws Exception{
        return send(SKILL+"assessments/"+saved.getLong("id")+"/publish",body("revision",saved.getLong("revision"),
            "expectedScore",previous.opt("currentScore"),"expectedBand",previous.opt("currentBand")));
    }
    public static JSONObject account()throws Exception{
        JSONObject me=AppContainer.REPOSITORY.mobileAccount();
        if(!"Referee".equalsIgnoreCase(me.optString("role")))throw new IllegalStateException("Cần tài khoản trọng tài.");
        return me;
    }
}
