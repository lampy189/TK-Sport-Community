package com.tksport.app;

import androidx.test.platform.app.InstrumentationRegistry;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.data.repository.ApiSportRepository;
import com.tksport.app.domain.model.ApiModels.*;
import org.json.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class BookingTest {
    private Card slot(long id,long court,String from,String to,int occupied) {
        return new Card(id,"A","","Open",25000,4-occupied,"badminton",false,
                new Slot(court,1,"2099-01-01",from,to,"","",4,occupied));
    }

    private static final class Fake extends ApiClient {
        JSONObject sent;
        String route;
        @Override public String request(String method,String path,JSONObject body,String key) {
            route=path;
            sent=body;
            if(path.contains("exceptions?"))return "[{sessionId:7,status:'Pending'}]";
            return "{orderId:81,amountVnd:200000,orderCode:'ABC'}";
        }
    }

    @Test public void quoteAndHoldConsecutiveSlots() throws Exception {
        Fake api=new Fake();
        List<Card> selected=Arrays.asList(slot(1,1,"08:00","09:00",0),slot(2,1,"09:00","10:00",0));
        assertEquals(200000,ApiSportRepository.quote(selected));
        Payment order=new ApiSportRepository(api).reserve(selected,true);
        assertTrue(order.canPay());
        assertEquals(81,order.id);
        assertEquals("/api/sessions/court-bookings",api.route);
        assertTrue(api.sent.getBoolean("needsReferee"));
        assertEquals("[1,2]",api.sent.getJSONArray("sessionIds").toString());
        assertEquals(2,api.sent.length());
    }

    @Test public void invalidHoldsNeverPosted() throws Exception {
        Fake api=new Fake();
        Card first=slot(1,1,"08:00","09:00",0);
        for(Card bad:Arrays.asList(first,slot(2,2,"09:00","10:00",0),slot(3,1,"10:00","11:00",0),slot(4,1,"09:00","10:00",1))) {
            try {new ApiSportRepository(api).reserve(Arrays.asList(first,bad),false);fail();}
            catch(IllegalArgumentException expected) {assertNull(api.route);}
        }
    }

    @Test public void eligibilityAndRegistration() throws Exception {
        Fake api=new Fake();
        ApiSportRepository repo=new ApiSportRepository(api);
        assertEquals("Pending",repo.exceptionStatus(7));
        try {repo.requestException(7,"  ");fail();} catch(IllegalArgumentException expected) {assertNull(api.sent);}
        repo.requestException(7," test ");
        assertEquals("/api/v1/skill-reviews/sessions/7/exceptions",api.route);
        assertEquals("test",api.sent.getString("reason"));
        assertTrue(repo.register(7,2).canPay());
        assertEquals(2,api.sent.getInt("quantity"));
    }

    @Test public void upcomingIgnoresInvalidAndPast() throws Exception {
        JSONArray rows=new JSONArray();
        for(int y:new int[]{2099,2001,2097,2098})
            rows.put(new JSONObject().put("valid",y!=2097).put("sessionDate",y+"-01-01").put("startTime","10:00:00"));
        assertTrue(ApiSportRepository.upcoming(rows).contains("01/01/2098"));
    }

    @Test public void liveCourtAndSocialScreens() throws Exception {
        org.junit.Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("liveApi")));
        JSONArray rows=new JSONArray(new ApiClient().request("GET","/api/sessions?sessionType=Social",null,null));
        checkScreen(0);
        if(rows.length()>0) checkScreen(rows.getJSONObject(0).getLong("id"));
    }

    private void checkScreen(long session) throws Exception {
        var intent=new android.content.Intent(InstrumentationRegistry.getInstrumentation().getTargetContext(),
                com.tksport.app.presentation.home.BookingActivity.class).putExtra("session",session);
        try(androidx.test.core.app.ActivityScenario<com.tksport.app.presentation.home.BookingActivity> scenario=
                    androidx.test.core.app.ActivityScenario.launch(intent)) {
            java.util.concurrent.atomic.AtomicBoolean ready=new java.util.concurrent.atomic.AtomicBoolean();
            long deadline=System.currentTimeMillis()+15000;
            while(!ready.get()&&System.currentTimeMillis()<deadline) {
                scenario.onActivity(a->{
                    String error=((android.widget.TextView)a.findViewById(R.id.booking_error)).getText().toString();
                    assertTrue(error,error.isEmpty());
                    ready.set(((android.widget.FrameLayout)a.findViewById(R.id.booking_body)).getChildCount()>0);
                });
                android.os.SystemClock.sleep(100);
            }
            assertTrue(ready.get());
            scenario.recreate();
            scenario.onActivity(a->assertNotNull(a.findViewById(session==0?R.id.booking_action:R.id.detail_title)));
        }
    }

    @Test public void storeFailureDoesNotHideSessions() throws Exception {
        ApiClient api=new ApiClient(){
            @Override public String request(String method,String path,JSONObject body,String key) throws Exception {
                if(path.startsWith("/api/sessions?")) return "[{id:42,sportName:'A',sessionDate:'2099-01-01',startTime:'08:00:00',endTime:'10:00:00',status:'Open',availableSlots:3}]";
                switch(path) {
                    case "/api/auth/me": return "{role:'Player',selectedVenueId:1}";
                    case "/api/auth/centers": return "{centers:[{id:1,name:'A'}]}";
                    case "/api/profile/me": return "{fullName:'A'}";
                    case "/api/v1/store/products": throw new java.io.IOException();
                    case "/api/notifications": return "{items:[]}";
                    case "/api/v1/commerce/payment/tickets": return "[]";
                    default: throw new AssertionError(path);
                }
            }
        };
        Home data=new ApiSportRepository(api).home();
        assertTrue(data.sessions.get(0).open());
        assertEquals(Collections.singleton("products"),data.failures);
    }

    @Test public void screensInflate() {
        var i=InstrumentationRegistry.getInstrumentation();
        i.runOnMainSync(()->{
            var ctx=new androidx.appcompat.view.ContextThemeWrapper(i.getTargetContext(),R.style.Theme_TKSport);
            var inflater=android.view.LayoutInflater.from(ctx);
            var root=inflater.inflate(R.layout.activity_booking,null,false);
            assertNotNull(root.findViewById(R.id.booking_action));
            var detail=inflater.inflate(R.layout.dialog_session_detail,(android.view.ViewGroup)root.findViewById(R.id.booking_body),true);
            assertNotNull(detail.findViewById(R.id.detail_quantity));
            var home=inflater.inflate(R.layout.activity_main,null,false);
            for(int id:new int[]{R.id.quick_court,R.id.next_ticket,R.id.filters,R.id.search_session}) assertNotNull(home.findViewById(id));
        });
    }
}