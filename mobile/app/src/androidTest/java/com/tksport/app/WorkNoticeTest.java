package com.tksport.app;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.test.runner.lifecycle.*;
import com.tksport.app.di.*;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.home.*;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;

public class WorkNoticeTest extends PersonnelJourney {
    private volatile boolean read,retried;
    private volatile int revision=1;
    private void launch(String role){
        VariantApi.fixture=new ApiClient(){
            @Override public String request(String method,String path,JSONObject data,String key)throws Exception{
                calls.add(method+" "+path);
                switch(path){
                    case "/api/auth/me":return "{role:'"+role+"',id:19,fullName:'Minh Anh'}";
                    case "/api/v1/sport-centers":return "{\"centers\":[],\"canViewAll\":true}";
                    case "/api/notifications/read-all":read=true;return "{}";
                    case "/api/notifications/email/4/retry":retried=true;return "{}";
                    case "/api/notifications/email":
                        return "[{id:4,title:'Thông báo ca làm',status:'"+(retried?"pending":"failed")+"',canRetry:"+!retried+"}]";
                    case "/api/notifications":
                        return new JSONObject().put("unread",read?0:1).put("items",new JSONArray().put(
                            new JSONObject().put("title","Cập nhật "+revision).put("id",revision)
                                .put("status",read?"read":"unread"))).toString();
                    default:throw new IllegalArgumentException(path);
                }
            }
        };
        runner.startActivitySync(new Intent(runner.getTargetContext(),LoginActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }
    private boolean waitView(String text,boolean tap){
        for(int i=0;i<100;i++){
            boolean[] seen={false};
            runner.runOnMainSync(()->{
                for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)){
                    View v=find(a.getWindow().getDecorView(),text);
                    if(v!=null&&v.isShown()&&(!tap||v.isEnabled())){
                        seen[0]=true;if(tap)v.performClick();return;
                    }
                }
            });
            if(seen[0])return true;
            SystemClock.sleep(100);
        }
        return false;
    }
    private void press(String label){assertTrue(label+" "+calls,waitView(label,true));}
    private void flow(String role)throws Exception{
        launch(role);
        press("Thông báo");
        if(role.equals("Referee"))assertTrue(waitView("Cập nhật 1",false));
        else waitFor("/api/notifications","Cập nhật 1");
        if(role.equals("Staff"))capture("inbox");
        press("Đọc tất cả (1)");
        assertTrue(waitView("Đọc tất cả",false));
        assertTrue(calls.contains("POST /api/notifications/read-all"));
        if(!role.equals("Referee"))waitFor("/api/notifications","Đã đọc");
        press("Email và thiết bị");
        assertTrue(waitView("Gửi thất bại",false));
    }
    @Test public void manager()throws Exception{flow("Manager");}
    @Test public void owner()throws Exception{flow("Owner");}
    @Test public void referee()throws Exception{flow("Referee");}
    @Test public void staffRetry()throws Exception{
        flow("Staff");capture("email");press("Gửi lại email");
        for(int i=0;i<60&&!retried;i++){
            AccessibilityNodeInfo root=runner.getUiAutomation().getRootInActiveWindow();
            if(root!=null)for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByViewId("android:id/button1"))
                n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            SystemClock.sleep(100);
        }
        assertTrue(calls.contains("POST /api/notifications/email/4/retry"));
        assertTrue(waitView("Đang chờ gửi",false));
    }
    @Test public void liveBanner()throws Exception{
        launch("Staff");
        assertTrue(waitView("1",false));
        revision=2;
        assertTrue(waitView("Cập nhật 2",false));capture("banner");press("Xem");
        waitFor("/api/notifications","Cập nhật 2");
    }
}
