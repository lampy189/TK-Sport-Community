package com.tksport.app;

import androidx.test.platform.app.InstrumentationRegistry;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.data.repository.TicketRepository;
import com.tksport.app.data.repository.TicketRepository.Action;
import org.json.*;
import org.junit.Test;
import java.util.*;
import static com.tksport.app.domain.model.TicketRules.*;
import static org.junit.Assert.*;

public class TicketTest {
    private final long now=time("2026-12-17T00:00:00.0000000+07:00");
    private JSONObject ticket() throws Exception {
        return new JSONObject("{id:2,orderId:4,status:'confirmed',orderStatus:'paid',valid:true,canManage:true,"
                +"sessionDate:'2026-12-17',startTime:'12:00:00',endTime:'14:00:00',ticketCode:'ABC',groupCode:'TEAM'}");
    }

    @Test public void invalidTicketsNeverShowQr() throws Exception {
        assertTrue(now>0);
        assertEquals(now,time("2026-12-16T17:00:00Z"));
        assertEquals("TEAM",checkIn(ticket(),now));
        assertEquals("ABC",checkIn(ticket().put("groupCode",JSONObject.NULL),now));
        for(String key:new String[]{"checkedIn","wholeCourt"}) assertEquals("",checkIn(ticket().put(key,true),now));
        for(String key:new String[]{"cancelled","exchanged","invalidated","expired"}) assertEquals("",checkIn(ticket().put("status",key),now));
        assertEquals("",checkIn(ticket().put("sessionStatus","suspended"),now));
        assertEquals("",checkIn(ticket().put("valid",false),now));
        assertEquals("",checkIn(ticket(),now+14*3600000L));
    }

    @Test public void cancellationBoundaryAndWholeCourt() throws Exception {
        JSONObject t=ticket();
        assertTrue(cancel(t,Collections.singletonList(t),now));
        assertFalse(cancel(t,Collections.singletonList(t),now+1));
        assertFalse(cancel(ticket().put("canManage",false),Collections.emptyList(),now));
        assertFalse(cancel(ticket().put("pendingChangeId",2),Collections.emptyList(),now));
        JSONObject court=t.put("wholeCourt",true);
        assertFalse(cancel(court,Arrays.asList(court,ticket().put("startTime","11:00:00")),now));
        assertFalse(cancel(court,Arrays.asList(court,ticket().put("checkedIn",true)),now));
    }

    @Test public void issueRequiresAuthorityAndDisruption() throws Exception {
        JSONObject t=ticket().put("canResolveIssue",true);
        assertFalse(resolve(t,now));
        assertTrue(resolve(t.put("sessionStatus","cancelled"),now));
        assertFalse(resolve(t.put("refundStatus","requested"),now));
    }

    @Test public void pendingAndExpired() throws Exception {
        JSONObject t=ticket().put("orderStatus","pending").put("expiresAt","2026-12-17T00:01:00+07:00");
        assertEquals("pending",state(t,now));
        assertEquals("expired",state(t,now+60000));
        assertEquals("review_required",state(t.put("paymentStatus","review_required"),now));
    }

    private static final class Fake extends ApiClient {
        String path,method;
        JSONObject payload;
        String response="{}";
        @Override public String request(String verb,String endpoint,JSONObject body,String key) {
            method=verb;path=endpoint;payload=body;return response;
        }
    }

    @Test public void paymentOnlyUsesHttpsAndBackendStatus() throws Exception {
        Fake fake=new Fake();
        TicketRepository repo=new TicketRepository(fake);
        fake.response="{paymentUrl:'http://example.org/checkout'}";
        try { repo.process(2);fail(); } catch(IllegalArgumentException expected) {}
        fake.response="{paymentUrl:'https://example.org/checkout'}";
        assertEquals("https://example.org/checkout",repo.process(2));
        assertEquals("/api/v1/commerce/payment/orders/2/process",fake.path);
        fake.response="{status:'paid'}";
        assertEquals("paid",repo.order(2,true).getString("status"));
        assertEquals("POST",fake.method);
        assertEquals("/api/v1/commerce/payment/orders/2/refresh",fake.path);
        repo.order(2,false);
        assertEquals("GET",fake.method);
    }

    @Test public void actionsUseTicketOrChangeId() throws Exception {
        Fake fake=new Fake();
        TicketRepository repo=new TicketRepository(fake);
        repo.submit(Action.CANCEL,2,0);
        assertEquals("/api/v1/commerce/payment/tickets/2/cancel",fake.path);
        repo.submit(Action.CHANGE,2,31);
        assertEquals("/api/ticket-aftercare/tickets/2/change",fake.path);
        assertEquals(31,fake.payload.getLong("sessionId"));
        repo.submit(Action.WITHDRAW,44,0);
        assertEquals("/api/ticket-aftercare/changes/44/cancel",fake.path);
        repo.submit(Action.REFUND,2,0);
        assertEquals("/api/ticket-aftercare/tickets/2/refund",fake.path);
        assertEquals("POST",fake.method);
    }

    @Test public void qrRoundTrip() throws Exception {
        for(String expected:new String[]{"TEAM-234-A","https://example.org/pay?order=2&reference=abc"}) {
            android.graphics.Bitmap bitmap=com.tksport.app.presentation.home.TicketActivity.encodeQr(expected);
            int w=bitmap.getWidth();
            int[] rgb=new int[w*w];
            bitmap.getPixels(rgb,0,w,0,0,w,w);
            var input=new com.google.zxing.RGBLuminanceSource(w,w,rgb);
            var binary=new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(input));
            assertEquals(expected,new com.google.zxing.qrcode.QRCodeReader().decode(binary).getText());
        }
    }

    @Test public void layoutInflates() {
        var i=InstrumentationRegistry.getInstrumentation();
        i.runOnMainSync(()->{
            var ctx=new androidx.appcompat.view.ContextThemeWrapper(i.getTargetContext(),R.style.Theme_TKSport);
            var root=android.view.LayoutInflater.from(ctx).inflate(R.layout.activity_tickets,null,false);
            for(int id:new int[]{R.id.ticket_toolbar,R.id.ticket_refresh,R.id.ticket_content}) assertNotNull(root.findViewById(id));
        });
    }
}