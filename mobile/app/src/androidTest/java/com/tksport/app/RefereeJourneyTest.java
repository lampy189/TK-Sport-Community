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




public class RefereeJourneyTest {
    private final android.app.Instrumentation runner=InstrumentationRegistry.getInstrumentation();
    private final List<String> unexpected=Collections.synchronizedList(new ArrayList<>());
    private static final Class<?> REF=RefereeActivity.class;
    private volatile JSONObject last;
    private volatile boolean noticeRead;
    private static final String GAME="{id:11,sessionId:11,name:'Badminton',court:'Sân 1',sportName:'Badminton',courtName:'Sân 1',sessionDate:'2099-01-01',startTime:'18:00:00',endTime:'20:00:00',referees:[{id:7,accepted:false}]}";
    @Before public void start(){
        VariantApi.fixture=new ApiClient(){
            @Override public String request(String method,String path,JSONObject body,String key)throws Exception{
                if(method.equals("GET")){
                    if(path.equals("/api/auth/centers"))return "{centers:[{id:2,name:'Cơ sở Đông'}]}";
                    if(path.equals("/api/auth/me"))return "{selectedVenueId:2,role:'Referee',id:'7',fullName:'Minh',email:'demo@example.com'}";
                    if(path.equals("/api/shifts/mine")||path.equals("/api/v1/referee/sessions")||path.startsWith("/api/stock/referee-supplies?date="))return "["+GAME+"]";
                    if(path.equals("/api/v1/referee/sessions/11/attendees"))return "[{fullName:'An',checkedIn:false}]";
                    if(path.equals("/api/v1/skill/sessions"))return "["+GAME.replace("2099","2020")+"]";
                    if(path.equals("/api/v1/skill/sessions/11/attendees"))return "[{playerId:3,profileId:5,name:'An',band:'B2'}]";
                    if(path.startsWith("/api/v1/skill-reviews/"))return "[{id:4,player:'An',sport:'Badminton',status:'Pending',reason:'Test'}]";
                    if(path.equals("/api/stock/referee-supplies/11"))return "{session:"+GAME+",allocations:[{name:'Cầu',productId:2,outstanding:5,reportedUsed:2,returnOffered:3}]}";
                    if(path.equals("/api/stock/referee-supplies/products"))return "[{id:2,name:'Cầu',availableQuantity:10,baseUnit:'quả'}]";
                    if(path.equals("/api/notifications"))return "{items:[{id:1,status:'unread',title:'Phân công',referenceType:'referee_shift_assigned'}]}";
                }
                if(method.equals("POST")){
                    if(path.equals("/api/notifications/1/read")){noticeRead=true;return "{}";}
                    if(path.equals("/api/auth/dev-login")){last=body;return "{role:'Referee'}";}
                    if(path.equals("/api/v1/commerce/payment/check-in/inspect"))return "{ticketId:8,ticketCode:'ABC',holderName:'An',groupSeats:[{ticketId:8,holderName:'An'},{ticketId:9,holderName:'Lan'}]}";
                    if(path.equals("/api/v1/commerce/payment/check-in/confirm")){last=body;return "{ticketId:8,ticketCode:'ABC',holderName:'An',checkedIn:true}";}
                    if(path.equals("/api/v1/skill/sessions/11/players/3/assessment"))return "{id:3,currentScore:40,currentBand:'B3',revision:1,status:'draft'}";
                    if(path.equals("/api/v1/skill/assessments/3/publish")){last=body;return "{status:'published',totalScore:60}";}
                    if(path.equals("/api/shifts/11/accept")||path.equals("/api/stock/referee-supplies/11/products/2/usage")
                        ||path.equals("/api/v1/skill-reviews/exceptions/4/decision")||path.equals("/api/v1/skill-reviews/appeals/4/review")){
                        last=body;return "{}";
                    }
                }
                if(method.equals("PUT")&&path.equals("/api/v1/skill/assessments/3")&&body.optInt("overallScore")==7)
                    return "{id:3,revision:2,currentScore:40,currentBand:'B3',status:'draft',totalScore:60}";
                unexpected.add(method+" "+path);
                throw new IllegalArgumentException(path);
            }
        };
        runner.startActivitySync(new Intent(runner.getTargetContext(),LoginActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        text(REF,"Ca của tôi",false);
    }
    @After public void stop()throws Exception{
        runner.runOnMainSync(()->{
            for(Stage stage:new Stage[]{Stage.RESUMED,Stage.PAUSED,Stage.STOPPED})
                for(Activity a:new ArrayList<>(ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage)))a.finish();
        });
        runner.waitForIdleSync();
        AppContainer.IO.submit(()->{}).get();
        VariantApi.fixture=null;
        assertTrue("Unexpected referee request: "+unexpected,unexpected.isEmpty());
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


    private <T extends View> T first(View view,Class<T> type){
        if(type.isInstance(view))return type.cast(view);
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            T match=first(((ViewGroup)view).getChildAt(i),type);if(match!=null)return match;
        }
        return null;
    }
    private <T extends View> void input(Class<T> type,Consumer<T> operation){
        await(REF,a->first(a.getWindow().getDecorView(),type)!=null,a->operation.accept(first(a.getWindow().getDecorView(),type)));
    }
    private void press(String label){text(REF,label,true);}
    private void dialog(){
        for(int i=0;i<50;i++){
            android.view.accessibility.AccessibilityNodeInfo root=runner.getUiAutomation().getRootInActiveWindow();
            if(root!=null)for(android.view.accessibility.AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByViewId("android:id/button1"))
                if(n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))return;
            SystemClock.sleep(100);
        }
        fail("Missing confirmation");
    }
    private JSONObject submitted(){
        await(REF,a->last!=null,a->{});
        return last;
    }
    @Test public void shift()throws Exception{
        capture("referee");press("Ca của tôi");text(REF,"Nhận ca",false);capture("referee-shifts");
        press("Nhận ca");dialog();assertNotNull(submitted());
    }
    @Test public void checkIn()throws Exception{
        press("Điểm danh");press("Mở điểm danh");input(EditText.class,v->v.setText("ABC"));press("Kiểm tra vé");
        text(REF,"Lan",false);capture("referee-ticket");input(CheckBox.class,View::performClick);
        press("Xác nhận điểm danh");text(REF,"Đã điểm danh",false);
        assertEquals(8,submitted().getInt("expectedTicketId"));assertEquals(11,last.getInt("sessionId"));
    }
    @Test public void secondSeat()throws Exception{
        press("Điểm danh");press("Mở điểm danh");input(EditText.class,v->v.setText("ABC"));press("Kiểm tra vé");
        text(REF,"Lan",false);
        await(REF,a->find(a.getWindow().getDecorView(),"Lan")!=null,a->{
            ViewGroup box=(ViewGroup)find(a.getWindow().getDecorView(),"Lan").getParent();
            View confirm=find(box,"Xác nhận điểm danh");
            assertFalse(confirm.isEnabled());
            first(box,CheckBox.class).performClick();confirm.performClick();
        });
        assertEquals(9,submitted().getInt("expectedTicketId"));
    }
    @Test public void assessment()throws Exception{
        press("Đánh giá kỹ năng");press("Danh sách người chơi");press("Chấm điểm");
        input(Spinner.class,v->v.setSelection(7));press("Lưu nháp");text(REF,"Đã lưu nháp.",false);
        press("Công bố kết quả");dialog();text(REF,"Đã công bố.",false);
        assertEquals(2,submitted().getInt("revision"));assertEquals(40,last.getInt("expectedScore"));
    }
    @Test public void exception()throws Exception{
        press("Ngoại lệ trình độ");input(EditText.class,v->v.setText("Đã đối chiếu"));press("Duyệt");dialog();
        assertTrue(submitted().getBoolean("approved"));
    }
    @Test public void review()throws Exception{
        press("Khiếu nại đánh giá");input(EditText.class,v->v.setText("Nhận xét"));press("Gửi nhận xét nội bộ");dialog();
        assertEquals("Nhận xét",submitted().getString("reason"));
    }
    @Test public void stock()throws Exception{
        press("Vật tư buổi chơi");press("Xem vật tư");press("Báo dùng và trả lại");dialog();
        assertEquals(2,submitted().getInt("usedQuantity"));assertEquals(3,last.getInt("returnQuantity"));
    }
    @Test public void staffPortal()throws Exception{
        AppContainer.REPOSITORY.refereeLogin("demo@example.com",-1);
        assertEquals("staff",last.getString("portal"));
        assertTrue(last.isNull("venueId"));
        assertTrue(AppContainer.REPOSITORY.isReferee());
    }
    @Test public void notification(){
        press("Thông báo");text(REF,"Phân công",false);press("Ca của tôi");text(REF,"Nhận ca",false);
        assertTrue(noticeRead);
    }
}
