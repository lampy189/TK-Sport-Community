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




public class GuestJourneyTest {
    private final android.app.Instrumentation runner=InstrumentationRegistry.getInstrumentation();
    private final List<String> unexpected=Collections.synchronizedList(new ArrayList<>());
    private static final String SESSION="{id:11,sportCode:'Badminton',sportName:'Cầu lông',courtName:'Sân 01',venueName:'Cơ sở Đông',sessionDate:'2099-08-21',startTime:'18:00:00',endTime:'20:00:00',timeLabel:'18:00 – 20:00',band:'B2',priceVnd:75000,availableSlots:8,capacity:8,occupiedPlaces:0,status:'Open',courtId:5,timeSlotId:4}";

    @Before public void start(){
        VariantApi.fixture=new ApiClient(){
            @Override public String request(String method,String path,JSONObject body,String key)throws Exception{
                if(method.equals("POST")&&path.equals("/api/chatbot/ask"))
                    return "{answer:'Hãy đăng nhập để xem vé.',mode:'login_required'}";
                if(method.equals("GET")){
                    if(path.equals("/api/auth/me"))throw new com.tksport.app.domain.repository.ApiException(401,"Guest");
                    if(path.equals("/api/auth/centers"))return "{centers:[{id:2,name:'Cơ sở Đông'}]}";
                    if(path.equals("/api/sessions"))return "["+SESSION+"]";
                    if(path.equals("/api/sessions/time-slots"))return "[{id:4,label:'18:00 – 20:00'}]";
                    if(path.startsWith("/api/sessions?fromDate="))return "["+new JSONObject(SESSION)
                            .put("sessionDate",path.split("fromDate=")[1].split("&")[0])+"]";
                    if(path.startsWith("/api/sessions?sessionType=HourlyCourt"))return "["+SESSION+"]";
                    if(path.equals("/api/sessions/11"))return "{summary:"+SESSION+",publicParticipants:[{fullName:'An',playerId:3}]}";
                    if(path.equals("/api/profile/players/3"))return "{playerId:3,fullName:'An',friendshipStatus:'None'}";
                    if(path.startsWith("/api/late-entry"))return "[{sessionId:11,courtName:'Sân 01',sportName:'Badminton',endsAt:'2099-08-21T20:00:00+07:00',remaining:2,priceVnd:30000,revision:3,isOpen:true}]";
                }
                unexpected.add(method+" "+path);
                throw new IllegalArgumentException(path);
            }
        };
        runner.startActivitySync(new Intent(runner.getTargetContext(),LoginActivity.class)
                .setAction(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        text(GuestActivity.class,"Buổi chơi sắp diễn ra",false);
    }
    @After public void stop()throws Exception{
        runner.runOnMainSync(()->{
            for(Stage stage:new Stage[]{Stage.RESUMED,Stage.PAUSED,Stage.STOPPED})
                for(Activity a:new ArrayList<>(ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage)))a.finish();
        });
        runner.waitForIdleSync();
        AppContainer.IO.submit(()->{}).get();
        VariantApi.fixture=null;
        assertTrue("Unexpected guest request: "+unexpected,unexpected.isEmpty());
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


    @Test public void guestSchedule()throws Exception{
        capture("guest");
        tap(GuestActivity.class,R.id.filter_badminton);
        text(ScheduleActivity.class,"Cầu lông ▾",false);
        text(ScheduleActivity.class,"Xem bảng giờ theo tuần",true);
        text(ScheduleActivity.class,"Khung giờ",false);
        capture("guest-week");
    }
    @Test public void normalTicketNeedsLogin()throws Exception{
        text(GuestActivity.class,"Xem chi tiết",true);
        text(BookingActivity.class,"Đăng nhập để mua vé",false);
        capture("guest-detail");
        tap(BookingActivity.class,R.id.booking_action);
        tap(LoginActivity.class,R.id.guest_browse);
        text(GuestActivity.class,"Buổi chơi sắp diễn ra",false);
    }
    @Test public void lateTicketNeedsLogin(){
        tap(GuestActivity.class,R.id.open_late);
        text(ScheduleActivity.class,"Xem vé · 30.000 đ",true);
        text(BookingActivity.class,"Đăng nhập để mua vé",true);
        text(LoginActivity.class,"Tiếp tục với tư cách khách",false);
    }
    @Test public void publicProfileOnly(){
        text(GuestActivity.class,"Xem chi tiết",true);
        text(BookingActivity.class,"Hồ sơ · An",true);
        text(MemberActivity.class,"Đăng nhập để kết bạn và nhắn tin",true);
        text(LoginActivity.class,"Tiếp tục với tư cách khách",false);
    }
    @Test public void publicAssistant(){
        tap(GuestActivity.class,R.id.open_ai);
        text(SupportActivity.class,"Hôm nay có buổi cầu lông nào còn chỗ?",true);
        tap(SupportActivity.class,R.id.support_send);
        text(SupportActivity.class,"Đăng nhập để xem thông tin của tôi",true);
        text(LoginActivity.class,"Tiếp tục với tư cách khách",false);
    }
    @Test public void hourlyCourtQuoteNeedsLogin(){
        tap(GuestActivity.class,R.id.quick_court);
        text(BookingActivity.class,"18:00 – 20:00   ·   600.000 đ",true);
        text(BookingActivity.class,"Đăng nhập để đặt sân · 600.000 đ",true);
        text(LoginActivity.class,"Tiếp tục với tư cách khách",false);
    }
    @Test public void privateCourtNeedsLogin(){
        text(GuestActivity.class,"Xem chi tiết",true);
        text(BookingActivity.class,"Bao sân · 600.000 đ",true);
        text(LoginActivity.class,"Tiếp tục với tư cách khách",false);
    }
}
