package com.tksport.app;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.test.runner.lifecycle.*;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.di.*;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.home.*;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;

public class OwnerJourneyTest extends PersonnelJourney {
    private volatile JSONObject submitted;
    private volatile int center;
    private static final String CENTERS="[{id:2,name:'Cơ sở Đông',active:true},{id:3,name:'Cơ sở Tây',active:true}]";
    @Before public void start(){
        VariantApi.fixture=new ApiClient(){
            @Override public String request(String method,String path,JSONObject data,String key)throws Exception{
                calls.add(method+" "+path);
                String json="[]";
                if(!method.equals("GET")){
                    submitted=data;
                    if(path.equals("/api/auth/center")){
                        center=data.optInt("venueId");
                        return new JSONObject().put("selectedVenueId",center==0?JSONObject.NULL:center).toString();
                    }
                    return "{}";
                }
                if(path.equals("/api/auth/me"))json="{id:'9',role:'Owner',fullName:'Minh Anh',centerSelectionEnabled:true,selectedVenueId:"+(center==0?"null":center)+"}";
                if(path.equals("/api/auth/centers")||path.equals("/api/v1/sport-centers"))json="{canViewAll:true,centers:"+CENTERS+"}";
                if(path.equals("/api/operations/overview"))json="{sessions:[{count:8}],tickets:[{status:'checkedin',count:34}]}";
                if(path.equals("/api/operations/setup"))json="{venues:"+CENTERS+",sports:[],courts:[],people:[],history:[]}";
                if(path.equals("/api/operations/access"))json="{users:[],requests:[],venues:"+CENTERS+"}";
                if(path.equals("/api/v1/owner-policies/options"))json="{venues:"+CENTERS+",products:[],sessions:[]}";
                if(path.equals("/api/v1/owner-policies"))json="[{id:4,name:'Giá sân',code:'GIA',version:1,kind:'policy',status:'submitted',submittedBy:3,value:'Giá mới'},{id:5,name:'Quy định',code:'QD',version:1,status:'submitted',submittedBy:9}]";
                if(path.startsWith("/api/v1/revenue/daily"))json="{from:'2026-01-01',to:'2026-01-03',days:[],totals:{goods:120000,social:780000,refunds:0,net:900000}}";
                if(path.startsWith("/api/v1/business-reports?"))json="{report:{currentOutstanding:[],inventory:[],supplies:[],reconciliations:[],centers:[]},totals:{goods:120000,social:780000,refunds:0,net:900000}}";
                if(path.equals("/api/notifications"))json="{items:[{id:1,title:'Yêu cầu bổ nhiệm',status:'unread',referenceType:'access_request',referenceId:2}]}";
                return new JSONTokener(json).nextValue().toString();
            }
        };
        runner.startActivitySync(new Intent(runner.getTargetContext(),LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }
    private void waitHome(String label){
        for(int i=0;i<100;i++){
            boolean[] ready={false};
            runner.runOnMainSync(()->{
                for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                    if(a instanceof OwnerActivity&&find(a.getWindow().getDecorView(),label)!=null)ready[0]=true;
            });
            if(ready[0])return;
            SystemClock.sleep(100);
        }
        fail(label+calls);
    }
    private void choose(String name){
        for(int i=0;i<50;i++){
            AccessibilityNodeInfo root=runner.getUiAutomation().getRootInActiveWindow();
            if(root!=null)for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText(name)){
                if(!name.contentEquals(String.valueOf(n.getText())))continue;
                while(n!=null&&!n.isClickable())n=n.getParent();
                if(n!=null&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;
            }
            SystemClock.sleep(100);
        }
        fail(name);
    }
    private void click(String name)throws Exception{
        js("[...document.querySelectorAll('button')].find(b=>b.textContent.trim()==='"+name+"')?.click()");
    }
    @Test public void ownerCenters()throws Exception{
        waitHome("Toàn chuỗi ▾");capture("home");
        AppContainer.REPOSITORY.personnelLogin("owner@example.com",-1,"Owner");
        assertEquals("staff",submitted.getString("portal"));assertTrue(submitted.isNull("venueId"));
        assertTrue(AppContainer.REPOSITORY.isOwner());assertFalse(AppContainer.REPOSITORY.isStaff());
        open("Toàn chuỗi ▾");choose("Cơ sở Tây");waitHome("Cơ sở Tây ▾");
        assertEquals(3,center);
        open("Cơ sở Tây ▾");choose("Toàn chuỗi");waitHome("Toàn chuỗi ▾");
        assertTrue(submitted.isNull("venueId"));
    }
    @Test public void business()throws Exception{
        open("Kinh doanh");waitFor("/api/v1/revenue/daily","Thu ròng");
        waitFor("/api/operations/overview","Vé đã điểm danh");capture("business");
        js("fetch('/api/v1/store/products').then(r=>window.denied=r.status)");
        for(int i=0;i<40&&!"403".equals(js("window.denied"));i++)SystemClock.sleep(100);
        assertEquals("403",js("window.denied"));assertFalse(calls.contains("GET /api/v1/store/products"));
    }
    @Test public void report()throws Exception{
        open("Báo cáo tổng hợp");waitFor("/api/v1/sport-centers","Cơ sở Tây");click("Xem báo cáo");
        waitFor("/api/v1/business-reports","In báo cáo");
    }
    @Test public void facilities()throws Exception{
        open("Cơ sở, sân và nhân sự");waitFor("/api/operations/setup","Cơ sở Đông");capture("venues");
        click("Thêm cơ sở");
        js("(()=>{const t=document.querySelector('.ops-form input[required]');Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(t,'Cơ sở Nam');t.dispatchEvent(new Event('input',{bubbles:true}))})()");
        click("Lưu");waitFor("POST /api/operations/venues","Đã lưu thay đổi");
        assertEquals("Cơ sở Nam",submitted.getString("name"));
        click("Sân");waitFor("/api/operations/setup","Thêm sân");
        click("Nhân sự");waitFor("/api/operations/setup","Chưa có nhân sự");
        click("Lịch sử");waitFor("/api/operations/setup","Chưa có thay đổi");
    }
    @Test public void policyApproval()throws Exception{
        open("Phê duyệt");waitFor("/api/ticket-aftercare/refunds","Mở danh sách");capture("approvals");
        click("Mở danh sách");waitFor("/api/v1/owner-policies/options","Chờ Owner khác duyệt");
        capture("policies");click("Xem xét");waitFor("/api/v1/owner-policies","Lý do quyết định");
        js("(()=>{let t=document.querySelector('.ops-page > form.ops-form textarea');Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype,'value').set.call(t,'Đã kiểm tra');t.dispatchEvent(new Event('input',{bubbles:true}))})()");
        assertEquals("true",js("[...document.querySelectorAll('button')].some(b=>b.textContent.trim()==='Duyệt'&&!b.disabled)"));
        click("Duyệt");waitFor("POST /api/v1/owner-policies/4/decision","Đã lưu");
        assertTrue(submitted.getBoolean("approve"));
    }
    @Test public void notification()throws Exception{
        open("Thông báo");waitFor("/api/notifications","Yêu cầu bổ nhiệm");
        js("document.querySelector('.inbox-entry-toggle').click()");
        waitFor("/api/notifications/1/read","Mở yêu cầu quyền tài khoản");
        click("Mở yêu cầu quyền tài khoản");waitFor("/api/operations/access","Đề xuất");
    }
    @Test public void tickets()throws Exception{
        open("Đổi & hoàn vé");waitFor("/api/ticket-aftercare/changes","Yêu cầu đổi vé");
        click("Hoàn tiền");waitFor("/api/ticket-aftercare/refunds","Hoàn tiền");
    }
    @Test public void incidents()throws Exception{
        open("Sự cố");waitFor("/api/ticket-aftercare/inbox","Sự cố");
        click("Thanh toán cần kiểm tra");waitFor("/api/ticket-recovery","Đối soát");
    }
    @Test public void exceptions()throws Exception{
        open("Ngoại lệ vận hành");waitFor("/api/issue-workflow/cases","Ngoại lệ vận hành");
        assertFalse(js("document.body.innerText").contains("Báo ngoại lệ chưa gắn"));
    }
}
