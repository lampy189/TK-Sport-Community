package com.tksport.app;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.data.repository.ApiSportRepository;
import com.tksport.app.domain.model.ApiModels.*;
import com.tksport.app.presentation.auth.LoginActivity;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class ApiIntegrationTest {
    private static class FakeApi extends ApiClient {
        String postedPath, key; JSONObject postedBody;
        @Override public String request(String method,String path,JSONObject body,String key)throws Exception {
            if(method.equals("POST")){postedPath=path;postedBody=body;this.key=key;}
            if(path.endsWith("/orders/cart"))return "{\"orderId\":21,\"orderCode\":\"ORD-21\",\"totalAmount\":900000,\"status\":\"Cart\"}";
            if(path.endsWith("/register"))return "{\"orderId\":22,\"orderCode\":\"SOC-22\",\"amountVnd\":80000,\"status\":\"Pending\"}";
            if(path.endsWith("/process"))return "{\"id\":88,\"referenceCode\":\"PAY-88\",\"status\":\"Pending\",\"paymentUrl\":\"https://pay.payos.vn/test\"}";
            if(path.endsWith("/orders/22"))return "{\"id\":22,\"orderCode\":\"SOC-22\",\"totalAmount\":80000,\"status\":\"Pending\"}";
            throw new AssertionError(path);
        }
    }
    @Test public void goodsCartUsesSeparateEndpointAndStableIdempotencyKey()throws Exception {
        FakeApi api=new FakeApi();ApiSportRepository repository=new ApiSportRepository(api);
        Map<Long,Integer> items=new LinkedHashMap<>();items.put(7L,2);
        Payment order=repository.createCart(items,"a-stable-request-key");
        assertEquals("/api/v1/store/orders/cart",api.postedPath);assertEquals("a-stable-request-key",api.key);
        assertEquals(7,api.postedBody.getJSONArray("items").getJSONObject(0).getLong("productId"));
        assertEquals(2,api.postedBody.getJSONArray("items").getJSONObject(0).getInt("quantity"));
        assertTrue(order.goods);assertEquals(900000,order.amount);
    }
    @Test public void socialCheckoutKeepsOrderIdAndAmountInsteadOfPaymentId()throws Exception {
        FakeApi api=new FakeApi();ApiSportRepository repository=new ApiSportRepository(api);
        Payment hold=repository.register(3);assertFalse(hold.goods);assertEquals(22,hold.id);
        Payment checkout=repository.checkout(hold.id,false);assertEquals(22,checkout.id);assertEquals(80000,checkout.amount);assertEquals("https://pay.payos.vn/test",checkout.url);
    }
    @Test public void anonymousDevelopmentRequestUsesValidCsrfButRejectsUnknownAccount()throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("liveApi")));
        try {
            new ApiSportRepository(new ApiClient()).developmentLogin("mobile-smoke-"+UUID.randomUUID()+"@example.invalid",1);
            fail("Unknown account must be rejected");
        } catch(com.tksport.app.domain.repository.ApiException e) {
            assertEquals(404,e.status);assertFalse(e.getMessage().contains("invalid_csrf"));
        }
    }
    @Test public void playerHomeReadsExistingAccountWhenProvided() throws Exception {
        String email=InstrumentationRegistry.getArguments().getString("playerEmail", "");
        Assume.assumeTrue("Supply playerEmail for authenticated live verification", !email.isEmpty());
        com.tksport.app.domain.repository.SportRepository repository=com.tksport.app.di.AppContainer.REPOSITORY;
        long center=Long.parseLong(InstrumentationRegistry.getArguments().getString("centerId", "1"));
        try {
            repository.developmentLogin(email,center);
            Home home=repository.home();assertEquals("Player",home.profile.role);assertFalse(home.centerName.isEmpty());
            assertNotNull(repository.orders(true));assertNotNull(repository.orders(false));
            try(ActivityScenario<com.tksport.app.presentation.home.MainActivity> scenario=ActivityScenario.launch(com.tksport.app.presentation.home.MainActivity.class)) {
                AtomicBoolean loaded=new AtomicBoolean(false);long deadline=System.currentTimeMillis()+30000;
                while(!loaded.get()&&System.currentTimeMillis()<deadline){scenario.onActivity(a->loaded.set(((android.widget.TextView)a.findViewById(R.id.profile_name)).getText().toString().equals(home.profile.name)));android.os.SystemClock.sleep(200);}
                assertTrue("Authenticated profile should render",loaded.get());
                scenario.recreate();scenario.onActivity(a->assertEquals(home.profile.name,((android.widget.TextView)a.findViewById(R.id.profile_name)).getText().toString()));
            }
        } finally { repository.logout(); }
    }
    @Test public void homeLayoutInflatesWithAllNavigationSections() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            android.content.Context context=new androidx.appcompat.view.ContextThemeWrapper(InstrumentationRegistry.getInstrumentation().getTargetContext(),R.style.Theme_TKSport);
            android.view.View root=android.view.LayoutInflater.from(context).inflate(R.layout.activity_main,null,false);
            for(int id:new int[]{R.id.session_list,R.id.product_list,R.id.notification_list,R.id.profile_name,R.id.my_orders,R.id.my_tickets,R.id.bottom_navigation})assertNotNull(root.findViewById(id));
        });
    }
    @Test public void httpsTransportUsesExpectedDevelopmentCertificate() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("liveApi")));
        assertEquals("https://localhost:7207",BuildConfig.API_BASE_URL);
        assertFalse(android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted("localhost"));
        try(okhttp3.Response response=ApiClient.transport().newCall(new okhttp3.Request.Builder()
                .url(BuildConfig.API_BASE_URL+"/api/auth/centers").build()).execute()){
            assertEquals(200,response.code());
            java.security.cert.Certificate bundled;
            android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
            try(java.io.InputStream input=context.getResources().openRawResource(R.raw.tksport_dev_certificate)){
                bundled=java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(input);
            }
            assertArrayEquals(bundled.getEncoded(),response.handshake().peerCertificates().get(0).getEncoded());
        }
    }
    @Test public void developmentCertificateIsNotTrustedForOtherHosts() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("liveApi")));
        javax.net.ssl.HttpsURLConnection connection=(javax.net.ssl.HttpsURLConnection)new java.net.URL("https://"+(ApiClient.directRoute()?"10.0.2.2":"127.0.0.1")+":7207/api/auth/centers").openConnection();
        connection.setConnectTimeout(10000);connection.setReadTimeout(10000);
        try {connection.getResponseCode();fail("Debug certificate trust must be scoped to localhost");}
        catch(javax.net.ssl.SSLHandshakeException expected) { /* Trust remains restricted to localhost. */ }
        finally {connection.disconnect();}
    }
    @Test public void loginLoadsCentersFromLocalBackend()throws Exception {
        Assume.assumeTrue("Run with -e liveApi true", "true".equals(InstrumentationRegistry.getArguments().getString("liveApi")));
        List<Center> centers=new ApiSportRepository(new ApiClient()).centers();assertFalse(centers.isEmpty());
        try(ActivityScenario<LoginActivity> scenario=ActivityScenario.launch(LoginActivity.class)) {
            AtomicBoolean loaded=new AtomicBoolean(false);long deadline=System.currentTimeMillis()+20000;
            while(!loaded.get()&&System.currentTimeMillis()<deadline){scenario.onActivity(a->{MaterialAutoCompleteTextView input=a.findViewById(R.id.center_input);loaded.set(input.getAdapter()!=null&&input.getAdapter().getCount()>0);});android.os.SystemClock.sleep(200);}
            assertTrue("Real centers should render in dropdown",loaded.get());
            scenario.recreate();scenario.onActivity(a->{MaterialAutoCompleteTextView input=a.findViewById(R.id.center_input);assertTrue(input.getAdapter().getCount()>0);});
        }
    }
    @Test public void liveSessionDetailMatchesSummary() throws Exception {
        Assume.assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("liveApi")));
        ApiClient api = new ApiClient();
        org.json.JSONArray sessions = new org.json.JSONArray(api.request("GET","/api/sessions?sessionType=Social",null,null));
        Assume.assumeTrue(sessions.length()>0);
        JSONObject summary = sessions.getJSONObject(0);
        SessionDetail detail = new ApiSportRepository(api).sessionDetail(summary.getLong("id"));
        assertEquals(summary.getLong("id"), detail.session.id);
        assertEquals(summary.getLong("priceVnd"), detail.session.price);
        assertTrue(detail.maxTickets() >= 0 && detail.maxTickets() <= 8);
    }
    @Test public void groupBookingRespectsRemainingSeatsAndPostsChosenQuantity() throws Exception {
        Card session=new Card(3,"Test","","Open",80000,10,"badminton",false);
        assertEquals(3,new SessionDetail(session,"","","",15,5).maxTickets());
        assertEquals(0,new SessionDetail(session,"","","",15,8).maxTickets());
        FakeApi api=new FakeApi();
        new ApiSportRepository(api).register(3,3);
        assertEquals("/api/sessions/3/register",api.postedPath);
        assertEquals(3,api.postedBody.getInt("quantity"));
        try { new ApiSportRepository(api).register(3,9);fail(); }
        catch(IllegalArgumentException expected) { assertEquals(3,api.postedBody.getInt("quantity")); }
    }}

