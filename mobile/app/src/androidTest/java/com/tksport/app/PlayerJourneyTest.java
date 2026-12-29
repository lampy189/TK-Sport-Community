package com.tksport.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.*;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.di.*;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.home.*;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import org.json.*;
import org.junit.*;
import java.io.*;
import java.util.*;
import java.util.function.*;
import static org.junit.Assert.*;




public class PlayerJourneyTest {
    private final android.app.Instrumentation runner=InstrumentationRegistry.getInstrumentation();
    private final Fake api=new Fake();
    private static final class Fake extends ApiClient {
        volatile int seats,orders;
        volatile boolean retried,reviewed,held,shared,emptyCourt,whole,free;
        final String offer="[{sessionId:11,sportName:'Badminton',courtName:'Sân 01',endsAt:'2099-08-21T20:00:00+07:00',remaining:2,priceVnd:30000,basePriceVnd:75000,revision:37,isOpen:true}]";
        volatile boolean paid,read,loggedOut;
        volatile String fullName="Minh Anh";
        final String slot="{id:11,sportCode:'Badminton',sportName:'Cầu lông',courtName:'Sân 01',venueName:'TKSC Vĩnh Phúc',sessionDate:'2099-08-21',startTime:'18:00:00',endTime:'20:00:00',timeLabel:'18:00 – 20:00',band:'B',priceVnd:75000,availableSlots:4,capacity:8,occupiedPlaces:4,status:'Open'}";
        @Override public String request(String method,String path,JSONObject body,String key)throws Exception {
            if(path.startsWith("/api/sessions?fromDate=")){
                String day=path.split("fromDate=")[1].split("&")[0];
                return "["+new JSONObject(slot).put("sessionDate",day).put("timeSlotId",4).put("isEligibleSuggestion",true)+"]";
            }
            if(path.startsWith("/api/sessions?"))return "["+slot+"]";
            switch(path) {
                case "/api/sessions/time-slots":return "[{id:4,label:'18:00 – 20:00'}]";
                case "/api/late-entry":case "/api/late-entry?sessionId=11":return offer;
                case "/api/late-entry/11/holds":
                    held=method.equals("POST")&&body.getLong("expectedRevision")==37&&body.getInt("quantity")==1;
                    return "{orderId:42}";
                case "/api/notifications/email":return retried?"[{id:7,title:'Thông tin vé',status:'pending'}]":"[{id:7,title:'Thông tin vé',status:'failed',canRetry:true}]";
                case "/api/notifications/email/7/retry":retried=method.equals("POST");return "";
                case "/api/profile/players/3":return "{playerId:3,fullName:'An',bio:'Chơi tối thứ ba',friendshipStatus:'Accepted'}";
                case "/api/v1/commerce/payment/orders/42/review":reviewed=method.equals("POST")&&body.getString("reason").length()>=10;return "{}";
                case "/api/invitations/sessions/11":return "{id:45}";
                case "/api/community/messages":
                    shared=body.getString("content").contains("[TKSC_SESSION:")&&body.getLong("recipientPlayerId")==3;return "{}";
                case "/api/auth/logout":loggedOut=true;return "";
                case "/api/auth/me":if(loggedOut)throw new com.tksport.app.domain.repository.ApiException(401,"Signed out");return "{role:'Player',id:'987654321',selectedVenueId:'2'}";
                case "/api/auth/centers":return "{centers:[{id:2,name:'TKSC Vĩnh Phúc'},{id:1,name:'TKSC Hà Nội'}]}";
                case "/api/profile/me":if(method.equals("PUT"))fullName=body.getString("fullName");return "{fullName:'"+fullName+"',role:'Player',email:'test@example.org',sportProfiles:[{sportName:'Cầu lông',currentBand:'B',currentScore:65}]}";
                case "/api/notifications":return "{items:[{id:9,title:'Đơn hàng đã sẵn sàng',referenceType:'goods_ready',referenceId:94,status:'"+(read?"read":"unread")+"'}],unread:"+(read?0:1)+"}";
                case "/api/notifications/9/read":case "/api/notifications/read-all":read=true;return "";
                case "/api/sessions/11":
                    JSONObject detail=new JSONObject(slot);
                    if(emptyCourt)detail.put("occupiedPlaces",0).put("availableSlots",8);
                    if(free)detail.put("priceVnd",0);
                    return "{summary:"+detail+",publicParticipants:[{playerId:3,fullName:'An'}]}";
                case "/api/sessions/court-bookings":
                    whole=method.equals("POST")&&body.getJSONArray("sessionIds").getLong(0)==11&&!body.getBoolean("needsReferee");
                    return "{orderId:42,amountVnd:600000,wholeCourt:true}";
                case "/api/sessions/11/register":
                    seats=body.getInt("quantity");
                    return "{orderId:42,orderCode:'TK-42',amountVnd:150000}";
                case "/api/v1/commerce/payment/orders/42/refresh":paid=true;
                case "/api/v1/commerce/payment/orders/42":return "{orderCode:'TK-42',totalAmount:150000,status:'"+(paid?"paid":"pending")+"',expiresAt:'2099-08-20T18:00:00+07:00'}";
                case "/api/v1/commerce/payment/orders/42/process":return "{paymentUrl:'https://example.org/test'}";
                case "/api/v1/commerce/payment/tickets":return paid?"[{id:77,orderId:42,sessionId:11,sportName:'Cầu lông',status:'confirmed',orderStatus:'paid',valid:true,sessionDate:'2099-08-21',startTime:'18:00:00',endTime:'20:00:00',ticketCode:'TEST-CODE',groupCode:'TEST-GROUP',amountVnd:75000}]":"[]";
                case "/api/v1/store/products":return "[{productId:7,sku:'T7',name:'Vợt cầu lông',category:'Vợt',unitPriceVnd:450000,quantityOnHand:4},{productId:8,sku:'B8',name:'Bóng Pickleball',category:'Bóng',unitPriceVnd:25000,quantityOnHand:5}]";
                case "/api/v1/store/orders/cart":orders++;return "{orderId:94,orderCode:'GH-94',totalAmount:450000,status:'Cart'}";
                case "/api/v1/commerce/my-goods-orders/94":return "{id:94,orderCode:'GH-94',totalAmount:450000,status:'Cart',paymentState:'Unpaid',canCancel:true}";
                case "/api/player/chatbot/ask":return "{answer:'Sân 01 còn 4 chỗ.'}";
                case "/api/community/members?limit=50&query=":return "[{playerId:3,fullName:'An',friendshipStatus:'Accepted'}]";
                case "/api/community/messages/3?limit=100":return "[{id:1,isMine:true,content:'Chào An!',createdAt:'2026-12-16T08:00:00Z'}]";
                default:throw new IllegalArgumentException("Unexpected test route "+path);
            }
        }
    }

    @Before public void start(){
        VariantApi.fixture=api;
        runner.getTargetContext().getSharedPreferences("goods_987654321_2",0).edit().clear().commit();
        runner.startActivitySync(new Intent(runner.getTargetContext(),LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        await(MainActivity.class,a->a.<TextView>findViewById(R.id.welcome_name).getText().toString().contains("Minh Anh"),a->{});
    }
    @After public void stop()throws Exception{
        runner.runOnMainSync(()->{
            for(Stage stage:new Stage[]{Stage.RESUMED,Stage.PAUSED,Stage.STOPPED})
                for(Activity a:new ArrayList<>(ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage)))a.finish();
        });
        runner.waitForIdleSync();
        AppContainer.IO.submit(()->{}).get();
        VariantApi.fixture=null;
    }

    private void await(Class<?> type,Predicate<Activity> ready,Consumer<Activity> action){
        long deadline=SystemClock.elapsedRealtime()+10000;
        boolean[] done={false};
        while(!done[0]&&SystemClock.elapsedRealtime()<deadline){
            runner.runOnMainSync(()->{
                for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                    if(type.isInstance(a)&&ready.test(a)){action.accept(a);done[0]=true;break;}
                }
            });
            if(!done[0])SystemClock.sleep(80);
        }
        assertTrue("Timed out waiting for "+type.getSimpleName(),done[0]);
        runner.waitForIdleSync();
    }
    private View find(View v,String text){
        if(!v.isShown())return null;
        if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            View child=find(((ViewGroup)v).getChildAt(i),text);
            if(child!=null)return child;
        }
        return null;
    }
    private void text(Class<?> type,String value,boolean press){
        await(type,a->find(a.getWindow().getDecorView(),value)!=null,a->{if(press)find(a.getWindow().getDecorView(),value).performClick();});
    }
    private void tap(Class<?> type,int id){
        await(type,a->{View v=a.findViewById(id);return v!=null&&v.isShown()&&v.isEnabled();},a->a.findViewById(id).performClick());
    }
    private void capture(String name)throws Exception{
        if(!"true".equals(InstrumentationRegistry.getArguments().getString("screens")))return;
        SystemClock.sleep(550);
        Bitmap shot=runner.getUiAutomation().takeScreenshot();
        try(FileOutputStream out=new FileOutputStream(new File(runner.getTargetContext().getFilesDir(),name+".png"))){
            Bitmap.createScaledBitmap(shot,320,shot.getHeight()*320/shot.getWidth(),true).compress(Bitmap.CompressFormat.PNG,100,out);
        }
    }

    private void confirmDialog(){
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        if(android.os.Build.VERSION.SDK_INT<29)throw new AssertionError("Requires API 29+");
        runner.runOnMainSync(()->{
            for(View root:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                View button=root.findViewById(android.R.id.button1);
                if(button!=null&&button.isShown()){button.performClick();return;}
            }
            fail("Missing confirmation dialog");
        });
    }

    @androidx.test.filters.SdkSuppress(minSdkVersion=29)
    @Test public void sessionToGroupQr()throws Exception{
        capture("home");
        tap(MainActivity.class,R.id.session_join);
        await(BookingActivity.class,a->a.findViewById(R.id.detail_quantity)!=null,a->{NumberPicker picker=a.findViewById(R.id.detail_quantity);picker.requestFocus();picker.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_DOWN));picker.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_DOWN));});
        await(BookingActivity.class,a->a.<TextView>findViewById(R.id.booking_action).getText().toString().contains("2 vé"),a->{});
        capture("booking");
        tap(BookingActivity.class,R.id.booking_action);
        confirmDialog();
        text(TicketActivity.class,"Tạo liên kết thanh toán payOS",true);
        assertEquals(2,api.seats);
        text(TicketActivity.class,"Mở payOS",false);
        tap(TicketActivity.class,R.id.ticket_refresh);
        text(TicketActivity.class,"Đã thanh toán",false);
        text(TicketActivity.class,"Vé của tôi",true);
        text(TicketActivity.class,"Xem vé",true);
        text(TicketActivity.class,"TEST-GROUP",false);
    }

    @androidx.test.filters.SdkSuppress(minSdkVersion=29)
    @Test public void productToOrder()throws Exception{
        tap(MainActivity.class,R.id.nav_shop);
        capture("shop");
        await(MainActivity.class,a->a.<LinearLayout>findViewById(R.id.product_list).getChildCount()>0,a->{
            LinearLayout list=a.findViewById(R.id.product_list);
            ((ViewGroup)list.getChildAt(0)).getChildAt(0).performClick();
        });
        text(ShopActivity.class,"Thêm và xem giỏ hàng",true);
        text(ShopActivity.class,"Tạo đơn hàng",true);
        confirmDialog();
        text(ShopActivity.class,"GH-94",false);
        assertEquals(1,api.orders);
    }

    @Test public void weeklySchedule(){
        tap(MainActivity.class,R.id.nav_sessions);
        tap(MainActivity.class,R.id.open_week);
        text(ScheduleActivity.class,"Chỉ hiện buổi đủ điều kiện trình độ",true);
        text(ScheduleActivity.class,"Cả hai môn ▾",false);
        text(ScheduleActivity.class,"Xem bảng giờ theo tuần",true);
        text(ScheduleActivity.class,"Khung giờ",false);
        text(ScheduleActivity.class,"Xem danh sách theo ngày",true);
    }

    @androidx.test.filters.SdkSuppress(minSdkVersion=29)
    @Test public void lateEntryToPayment(){
        tap(MainActivity.class,R.id.nav_sessions);
        tap(MainActivity.class,R.id.open_late);
        text(ScheduleActivity.class,"Xem vé · 30.000 đ",true);
        text(BookingActivity.class,"Giữ chỗ và thanh toán",true);
        confirmDialog();
        text(TicketActivity.class,"Tạo liên kết thanh toán payOS",false);
        assertTrue(api.held);
    }

    @androidx.test.filters.SdkSuppress(minSdkVersion=29)
    @Test public void emailRetry(){
        tap(MainActivity.class,R.id.nav_notifications);
        tap(MainActivity.class,R.id.open_delivery);
        text(DeliveryActivity.class,"Gửi lại email",true);
        confirmDialog();
        text(DeliveryActivity.class,"Đang chờ gửi",false);
        assertTrue(api.retried);
    }

    @androidx.test.filters.SdkSuppress(minSdkVersion=29)
    @Test public void wholeCourtFromDetails(){
        api.emptyCourt=true;
        tap(MainActivity.class,R.id.session_join);
        text(BookingActivity.class,"Bao sân · 600.000 đ",true);
        confirmDialog();
        text(TicketActivity.class,"Tạo liên kết thanh toán payOS",false);
        assertTrue(api.whole);
    }

    @Test public void freeSessionCannotBuy(){
        api.free=true;
        tap(MainActivity.class,R.id.session_join);
        text(BookingActivity.class,"Buổi miễn phí chưa mở đăng ký trực tuyến.",false);
        assertEquals(0,api.seats);
    }

    @Test public void memberFromParticipants(){
        tap(MainActivity.class,R.id.session_join);
        text(BookingActivity.class,"Hồ sơ · An",true);
        text(MemberActivity.class,"Chơi tối thứ ba",false);
    }

    @Test public void publicProfile(){
        tap(MainActivity.class,R.id.nav_profile);
        tap(MainActivity.class,R.id.open_community);
        text(CommunityActivity.class,"Xem hồ sơ",true);
        text(MemberActivity.class,"Chơi tối thứ ba",false);
        text(MemberActivity.class,"Nhắn tin",true);
        text(CommunityActivity.class,"Chào An!",false);
    }

    @Test public void reviewAndShareContracts() throws Exception {
        var tickets=new com.tksport.app.data.repository.TicketRepository(api);
        try{tickets.review(42,"ngắn");fail();}catch(IllegalArgumentException expected){}
        assertFalse(api.reviewed);
        tickets.review(42,"Đã chuyển khoản nhưng chưa có vé");
        assertTrue(api.reviewed);
        new com.tksport.app.data.repository.CommunityRepository(api).invite(11,3,false,new JSONObject(api.slot));
        assertTrue(api.shared);
    }

    @Test public void socialToChat(){
        tap(MainActivity.class,R.id.nav_profile);
        tap(MainActivity.class,R.id.open_community);
        text(CommunityActivity.class,"Nhắn tin",true);
        text(CommunityActivity.class,"Chào An!",false);
    }

    @Test public void noticeToOrder(){
        tap(MainActivity.class,R.id.nav_notifications);
        await(MainActivity.class,a->a.<LinearLayout>findViewById(R.id.notification_list).getChildCount()>0,
            a->a.<LinearLayout>findViewById(R.id.notification_list).getChildAt(0).performClick());
        text(ShopActivity.class,"GH-94",false);
        assertTrue(api.read);
    }

    @Test public void profileSurvivesRotationAndSaves()throws Exception{
        tap(MainActivity.class,R.id.nav_profile);
        capture("profile");
        tap(MainActivity.class,R.id.edit_profile);
        Activity[] first={null};
        await(MainActivity.class,a->true,a->{
            first[0]=a;
            a.<EditText>findViewById(R.id.edit_name).setText("Minh Anh Nguyễn");
            a.recreate();
        });
        await(MainActivity.class,a->a!=first[0]&&a.findViewById(R.id.edit_name).isShown(),a->{
            assertEquals("Minh Anh Nguyễn",a.<EditText>findViewById(R.id.edit_name).getText().toString());
        });
        tap(MainActivity.class,R.id.save_profile);
        text(MainActivity.class,"Minh Anh Nguyễn",false);
        assertEquals("Minh Anh Nguyễn",api.fullName);
    }

    @androidx.test.filters.SdkSuppress(minSdkVersion=29)
    @Test public void logoutReturnsToLogin()throws Exception{
        tap(MainActivity.class,R.id.nav_profile);
        tap(MainActivity.class,R.id.return_login);
        confirmDialog();
        await(LoginActivity.class,a->a.<AutoCompleteTextView>findViewById(R.id.center_input).getAdapter()!=null,a->assertTrue(api.loggedOut));
        capture("login");
    }

    @Test public void aiAnswer(){
        tap(MainActivity.class,R.id.nav_profile);
        tap(MainActivity.class,R.id.open_ai);
        text(SupportActivity.class,"Hôm nay có buổi cầu lông nào còn chỗ?",true);
        tap(SupportActivity.class,R.id.support_send);
        text(SupportActivity.class,"Sân 01 còn 4 chỗ.",false);
    }
}
