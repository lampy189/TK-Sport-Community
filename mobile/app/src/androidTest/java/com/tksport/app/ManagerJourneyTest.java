package com.tksport.app;

import android.app.*;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.*;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.*;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.di.*;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.home.*;
import org.json.JSONObject;
import org.junit.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;

public class ManagerJourneyTest extends PersonnelJourney {
    private volatile JSONObject decision;
    private volatile boolean paused;
    @Before public void start(){
        VariantApi.fixture=new ApiClient(){
            @Override public String putLateEntry(long id,boolean value){
                calls.add("PUT /api/late-entry/"+id+"/paused");paused=value;return "{}";
            }
            @Override public String request(String method,String path,JSONObject data,String key)throws Exception{
                calls.add(method+" "+path);
                String json="[]";
                if(path.equals("/api/auth/me"))json="{role:'Manager',id:9,fullName:'Minh Anh',selectedVenueId:2}";
                if(path.equals("/api/auth/centers")||path.equals("/api/v1/sport-centers"))json="{assignedVenueId:2,centers:[{id:2,name:'Cơ sở Đông',active:true}]}";
                if(path.equals("/api/auth/dev-login")){decision=data;return "{}";}
                if(path.equals("/api/operations/overview"))json="{sessions:[{status:'open',count:6}],tickets:[{status:'confirmed',count:24}],feedback:[]}";
                if(path.equals("/api/operations/setup"))json="{venues:[{id:2,name:'Cơ sở Đông',active:true}],courts:[],sports:[],people:[],history:[]}";
                if(path.equals("/api/operations/access"))json="{users:[],requests:[],venues:[{id:2,name:'Cơ sở Đông'}]}";
                if(path.equals("/api/sessions/manage/options"))json="{personnel:[],sports:[],courts:[],timeSlots:[]}";
                if(path.equals("/api/v1/owner-policies/options"))json="{products:[],sessions:[],venues:[{id:2,name:'Cơ sở Đông'}]}";
                if(path.equals("/api/late-entry/manage"))json="[{sessionId:11,sportName:'Cầu lông',venueName:'Cơ sở Đông',courtName:'Sân 1',endsAt:'2099-10-01T21:00:00+07:00',priceVnd:35000,basePriceVnd:50000,pricePercent:70,playing:3,confirmed:2,holds:0,remaining:3,isOpen:true,isPaused:"+paused+"}]";
                if(path.equals("/api/v1/skill-reviews/exceptions"))json="[{id:4,player:'An',sport:'Badminton',sessionDate:'2026-01-01',sessionId:11,status:'Pending'}]";
                if(path.endsWith("/decision")){decision=data;return "{}";}
                if(path.startsWith("/api/v1/revenue/daily"))json="{from:'2026-01-01',to:'2026-01-03',days:[],totals:{goods:12000,social:0,refunds:0,net:12000}}";
                if(path.equals("/api/notifications"))json="{items:[{id:1,title:'Yêu cầu mới',status:'unread',referenceType:'access_request',referenceId:2}]}";
                return new org.json.JSONTokener(json).nextValue().toString();
            }
        };
        runner.startActivitySync(new Intent(runner.getTargetContext(),LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }
    private void check(String name,String path,String label)throws Exception{
        calls.clear();open(name);waitFor(path,label);
        SystemClock.sleep(300);
        String text=js("document.body.innerText");
        assertFalse(text,text.contains("Không hiển thị được")||text.contains("Thao tác ngoài phạm vi"));
    }
    private void back(){
        runner.runOnMainSync(()->{
            for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                if(a instanceof StaffModuleActivity)a.finish();
        });
        runner.waitForIdleSync();
    }
    @Test public void account()throws Exception{
        AppContainer.REPOSITORY.personnelLogin("manager@example.com",-1,"Manager");
        assertEquals("staff",decision.getString("portal"));
        assertTrue(AppContainer.REPOSITORY.isManager());
        assertFalse(AppContainer.REPOSITORY.isStaff());
        for(int i=0;i<100;i++){
            boolean[] ready={false};
            runner.runOnMainSync(()->{
                for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                    if(a instanceof ManagerActivity&&find(a.getWindow().getDecorView(),"Báo cáo tổng hợp")!=null)ready[0]=true;
            });
            if(ready[0]){capture("home");return;}
            SystemClock.sleep(100);
        }
        fail("Manager home");
    }
    @Test public void schedule()throws Exception{
        check("Tổng quan vận hành","/api/operations/overview","Gửi phản hồi");capture("overview");back();
        check("Quản lý buổi chơi","/api/sessions/manage/options","Quản lý buổi chơi");capture("sessions");back();
        check("Chia ca","/api/sessions/manage","Chia ca");back();
        check("Điểm danh","/api/v1/referee/sessions","Điểm danh vào sân");
    }
    @Test public void salesSwitch()throws Exception{
        check("Vé giờ lẻ","/api/late-entry/manage","Tạm dừng bán");assertFalse(js("document.body.innerText").contains("NaN"));capture("late");
        js("[...document.querySelectorAll('button')].find(b=>b.textContent.includes('Tạm dừng bán')).click()");
        waitFor("PUT /api/late-entry/11/paused","Mở bán lại");assertTrue(paused);
        js("[...document.querySelectorAll('button')].find(b=>b.textContent.includes('Mở bán lại')).click()");
        waitFor("PUT /api/late-entry/11/paused","Tạm dừng bán");assertFalse(paused);
    }
    @Test public void access()throws Exception{
        check("Cơ sở & sân","/api/operations/setup","Cơ sở Đông");back();
        check("Thông báo","/api/notifications","Yêu cầu mới");
        js("document.querySelector('.inbox-entry-toggle').click()");
        waitFor("/api/notifications/1/read","Mở yêu cầu");
        js("[...document.querySelectorAll('button')].find(b=>b.textContent.includes('Mở yêu cầu')).click()");
        waitFor("/api/operations/access","Đề xuất");capture("access");
    }
    @Test public void reviews()throws Exception{
        check("Khiếu nại đánh giá","/api/v1/skill-reviews/appeals","Khiếu nại đánh giá");back();
        check("Ngoại lệ trình độ","/api/v1/skill-reviews/exceptions","Chấp nhận");
        js("(()=>{let t=document.querySelector('textarea');Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype,'value').set.call(t,'Đã kiểm tra trình độ');t.dispatchEvent(new Event('input',{bubbles:true}))})()");
        js("document.querySelector('button[value=approve]').click()");
        waitFor("POST /api/v1/skill-reviews/exceptions/4/decision","Ngoại lệ trình độ");
        assertTrue(decision.getBoolean("approved"));
    }
    @Test public void operations()throws Exception{
        check("Sự cố","/api/ticket-aftercare/inbox","Sự cố");back();
        check("Đổi & hoàn vé","/api/ticket-aftercare/changes","Yêu cầu đổi vé");back();
        check("Thanh toán","/api/ticket-recovery","Loại thanh toán");back();
        check("Ngoại lệ vận hành","/api/issue-workflow/cases","Ngoại lệ vận hành");
    }
    @Test public void separatedRoles()throws Exception{
        check("Tổng quan vận hành","/api/operations/overview","Gửi phản hồi");
        js("fetch('/api/v1/store/products').then(r=>window.blocked=r.status)");
        for(int i=0;i<40&&!"403".equals(js("window.blocked"));i++)SystemClock.sleep(100);
        assertEquals("403",js("window.blocked"));
        assertFalse(calls.contains("GET /api/v1/store/products"));
    }
    @Test public void inventory()throws Exception{
        check("Kho & vật tư","/api/stock/counts","Duyệt điều chỉnh kho");capture("stock");back();
        check("Chính sách & giá","/api/v1/owner-policies/options","Đề xuất phiên bản mới");
    }
    @Test public void reports()throws Exception{
        check("Thống kê doanh số","/api/v1/revenue/daily","Thu ròng");back();
        check("Báo cáo tổng hợp","/api/v1/sport-centers","Cơ sở Đông");
    }
}
