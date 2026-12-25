package com.tksport.app;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.data.repository.SupportRepository;
import com.tksport.app.domain.repository.ApiException;
import com.tksport.app.presentation.home.SupportActivity;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;

public final class SupportTest {
    private static final class Fixture extends ApiClient {
        String method,path;
        JSONObject data;
        @Override public String request(String verb,String endpoint,JSONObject payload,String key){
            method=verb;path=endpoint;data=payload;
            if(path.endsWith("/ask"))return "{answer:'Test',context:{question:'Test'},sources:[]}";
            if("GET".equals(verb))return "{messages:[{id:42,isStaff:true,hasImage:true}]}";
            return "";
        }
    }
    private final Fixture api=new Fixture();
    private final SupportRepository repo=new SupportRepository(api);

    @Test public void playerChatRetainsOnlyReturnedContext() throws Exception {
        try{repo.ask(" ?",null);fail();}catch(IllegalArgumentException ignored){}
        assertNull(api.path);
        JSONObject result=repo.ask("  Còn sân không? ",null);
        assertEquals("/api/player/chatbot/ask",api.path);
        assertEquals("Còn sân không?",api.data.getString("question"));
        assertFalse(api.data.has("context"));
        repo.ask("Ngày mai",result.getJSONObject("context"));
        assertEquals("Test",api.data.getJSONObject("context").getString("question"));
        assertFalse(api.data.has("userId"));
    }

    @Test public void scopedMessagesAndReports()throws Exception{
        assertTrue(repo.messages(7).getJSONObject(0).getBoolean("hasImage"));
        assertEquals("/api/ticket-aftercare/tickets/7/messages",api.path);
        repo.send(7,"Ảnh",null,"YWJj");
        assertEquals("POST",api.method);
        assertFalse(api.data.has("category"));
        assertEquals("YWJj",api.data.getString("imageBase64"));
        for(String category:new String[]{"payment","court","flood","refund","other"}){
            repo.send(7,"Nội dung báo cáo",category,null);
            assertEquals("/api/ticket-aftercare/tickets/7/reports",api.path);
            assertEquals(category,api.data.getString("category"));
        }
    }

    @Test public void invalidInputNeverPosts()throws Exception{
        try{repo.send(7,"",null,null);fail();}catch(IllegalArgumentException ignored){}
        try{repo.send(7,"ngắn","court",null);fail();}catch(IllegalArgumentException ignored){}
        try{repo.send(7,"nội dung thử nghiệm","invalid",null);fail();}catch(IllegalArgumentException ignored){}
        try{repo.send(7,"ảnh",null,new String(new char[2800001]));fail();}catch(IllegalArgumentException ignored){}
        try{repo.messages(0);fail();}catch(IllegalArgumentException ignored){}
        assertNull(api.path);
    }

    @Test public void registerDevice()throws Exception{
        try{repo.register("bad");fail();}catch(IllegalArgumentException ignored){}
        assertNull(api.path);
        repo.register("test-only-token");
        assertEquals("/api/community/fcm-token",api.path);
        assertEquals("Android",api.data.getString("deviceType"));
        assertEquals("test-only-token",api.data.getString("fcmToken"));
    }

    @Test public void chatStartsWithoutFirebaseAndRetainsDraft(){
        try(ActivityScenario<SupportActivity> scenario=ActivityScenario.launch(SupportActivity.class)){
            scenario.onActivity(a->{
                assertEquals(android.view.View.GONE,a.findViewById(R.id.support_attach).getVisibility());
                android.widget.LinearLayout messages=a.findViewById(R.id.support_history);
                assertTrue(messages.getChildCount()>1);
                messages.getChildAt(1).performClick();
                assertTrue(((android.widget.EditText)a.findViewById(R.id.support_input)).length()>0);
            });
            scenario.recreate();
            scenario.onActivity(a->{
                android.widget.EditText draft=a.findViewById(R.id.support_input);
                assertTrue(draft.length()>0);
                a.findViewById(R.id.support_refresh).performClick();
                assertEquals(0,draft.length());
            });
        }
    }

    @Test public void anonymousCannotReadPrivateSupport()throws Exception{
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("liveApi")));
        ApiClient client=new ApiClient();
        try{new SupportRepository(client).ask("Kiểm tra quyền",null);fail();}catch(ApiException expected){assertEquals(401,expected.status);}
        try{new SupportRepository(client).messages(7);fail();}catch(ApiException expected){assertEquals(401,expected.status);}
        try{client.supportImage(7,42);fail();}catch(ApiException expected){assertEquals(401,expected.status);}
    }
}