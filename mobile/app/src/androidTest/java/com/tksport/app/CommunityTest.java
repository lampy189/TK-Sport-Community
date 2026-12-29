package com.tksport.app;

import androidx.test.platform.app.InstrumentationRegistry;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.data.repository.CommunityRepository;
import com.tksport.app.domain.repository.ApiException;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;

public class CommunityTest {
    private static final class Fixture extends ApiClient {
        String method,path;
        JSONObject payload;
        @Override public String request(String verb,String endpoint,JSONObject body,String key) {
            method=verb;path=endpoint;payload=body;
            if(endpoint.equals("/api/invitations/sessions/45"))return "{existing:true}";
            if(!"GET".equals(verb))return "";
            switch(path){
                case "/api/auth/me":return "{id:'7',selectedVenueId:'2'}";
                case "/api/invitations":return "[{id:71,inviteeUserId:7,inviterUserId:11}]";
                case "/api/invitations/friends/4/eligible-sessions":return "[45]";
                case "/api/sessions?sessionType=Social":return "[{id:43},{id:45}]";
                case "/api/notifications":return "{items:[{id:8,referenceId:77,status:'unread'}],unread:1}";
                default:return "[]";
            }
        }
    }
    final Fixture api=new Fixture();
    final CommunityRepository repo=new CommunityRepository(api);

    @Test public void searchEncodesNamesAndLinksFriends()throws Exception {
        repo.members("  Hà & Nam ");
        assertTrue(api.path.endsWith("query=H%C3%A0+%26+Nam"));
        repo.connect(4);
        assertEquals(4,api.payload.getLong("targetPlayerId"));
        assertEquals("/api/community/friends/request",api.path);
        repo.respond(70,false);
        assertEquals("/api/community/friends/70/respond",api.path);
        assertFalse(api.payload.getBoolean("accept"));
        repo.remove(4);
        assertEquals("DELETE",api.method);
        assertEquals("/api/community/friends/4",api.path);
    }

    @Test public void invitationScopeAndChoice()throws Exception {
        JSONObject data=repo.invitations();
        assertEquals(7,data.getLong("user"));
        assertEquals(2,data.getLong("center"));
        JSONArray options=repo.eligible(4);
        assertEquals(1,options.length());
        assertEquals(45,options.getJSONObject(0).getLong("id"));
        repo.candidates(45);
        assertEquals("/api/invitations/sessions/45/candidates",api.path);
        assertFalse(repo.invite(45,4,true));
        assertEquals("/api/invitations/sessions/45",api.path);
        assertEquals("inviter",api.payload.getString("paymentChoice"));
        assertEquals(4,api.payload.getLong("friendPlayerId"));
        repo.invite(45,4,false);
        assertEquals("separate",api.payload.getString("paymentChoice"));
        repo.reply(71,true);
        assertEquals("/api/invitations/71/reply",api.path);
        assertTrue(api.payload.getBoolean("accept"));
    }

    @Test public void messagesLimitAndRead()throws Exception {
        try{repo.send(4,"  ");fail();}catch(IllegalArgumentException expected){}
        try{repo.send(4,new String(new char[2001]).replace((char)0,'a'));fail();}catch(IllegalArgumentException expected){}
        assertNull(api.path);
        repo.send(4,"  Xin chào  ");
        assertEquals("Xin chào",api.payload.getString("content"));
        assertEquals(4,api.payload.getLong("recipientPlayerId"));
        assertEquals("/api/community/messages",api.path);
        repo.read(4);
        assertEquals("/api/community/messages/4/read",api.path);
    }

    @Test public void notificationReadsAcceptEmptyResponses()throws Exception {
        JSONObject page=repo.notifications();
        assertEquals(1,page.getInt("unread"));
        repo.mark(page.getJSONArray("items").getJSONObject(0).getLong("id"));
        assertEquals("/api/notifications/8/read",api.path);
        repo.mark(0);
        assertEquals("POST",api.method);
        assertEquals("/api/notifications/read-all",api.path);
    }

    @Test public void layouts() {
        var i=InstrumentationRegistry.getInstrumentation();
        i.runOnMainSync(()->{
            var context=new androidx.appcompat.view.ContextThemeWrapper(i.getTargetContext(),R.style.Theme_TKSport);
            var inflater=android.view.LayoutInflater.from(context);
            var home=inflater.inflate(R.layout.activity_main,null,false);
            for(int id:new int[]{R.id.profile_friends,R.id.open_community,R.id.open_invitations,R.id.only_unread,R.id.read_all})
                assertNotNull(home.findViewById(id));
            var community=inflater.inflate(R.layout.activity_community,null,false);
            for(int id:new int[]{R.id.community_input,R.id.community_mode,R.id.community_content,R.id.community_submit})
                assertNotNull(community.findViewById(id));
            assertNotNull(inflater.inflate(R.layout.dialog_session_detail,null,false).findViewById(R.id.invite_friend));
        });
    }

    @Test public void realApiRequiresSession()throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("liveApi")));
        ApiClient client=new ApiClient();
        for(String path:new String[]{"/api/community/friends","/api/invitations","/api/notifications"}){
            try{client.request("GET",path,null,null);fail(path);}catch(ApiException expected){assertEquals(401,expected.status);}
        }
        try{client.watchNotifications(page->fail());fail();}catch(ApiException expected){assertEquals(401,expected.status);}
    }
}