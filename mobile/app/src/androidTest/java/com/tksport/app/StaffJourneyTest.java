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

public class StaffJourneyTest extends PersonnelJourney {
    private volatile String cartKey;
    private volatile JSONObject cart;
    @Before public void start(){
        VariantApi.fixture=new ApiClient(){
            @Override public String request(String method,String path,JSONObject data,String key)throws Exception{
                calls.add(method+" "+path);
                if(path.equals("/api/auth/me"))return "{role:'Staff',id:7,fullName:'Minh',selectedVenueId:2}";
                if(path.equals("/api/auth/centers"))return "{centers:[{id:2,name:'Cơ sở Đông'}]}";
                if(path.equals("/api/auth/dev-login"))return "{}";
                if(path.equals("/api/v1/store/orders/cart")){cart=data;cartKey=key;return "{\"orderId\":12}";}
                if(path.equals("/api/v1/commerce/goods-orders/12"))return "{\"id\":12,\"orderCode\":\"TK-12\",\"lines\":[],\"totalAmount\":12000}";
                String json="[]";
                if(path.equals("/api/v1/sport-centers"))json="{assignedVenueId:2,centers:[{id:2,name:'Cơ sở Đông',active:true}]}";
                if(path.startsWith("/api/v1/business-reports?"))json="{report:{currentOutstanding:[],inventory:[],supplies:[],reconciliations:[]},totals:{goods:12000,social:0,refunds:0,net:12000}}";
                if(path.startsWith("/api/v1/revenue/daily"))json="{from:'2026-01-01',to:'2026-01-03',days:[],totals:{goods:12000,social:0,refunds:0,net:12000}}";
                if(path.equals("/api/notifications"))json="{items:[{id:1,title:'Thông báo ca mới',status:'unread'}]}";
                if(path.equals("/api/v1/store/products"))json="[{productId:2,name:'Nước suối',sku:'WATER',category:'Drink',quantityOnHand:16,unitPriceVnd:12000}]";
                if(path.equals("/api/shifts/mine"))json="[{id:3,sessionDate:'2099-01-01',startTime:'08:00:00',endTime:'10:00:00',sportName:'Badminton',courtName:'Sân 1',status:'Open',staff:[{id:7,accepted:false}],referees:[]}]";
                return new org.json.JSONTokener(json).nextValue().toString();
            }
            @Override public byte[] image(long id){return new byte[0];}
        };
        runner.startActivitySync(new Intent(runner.getTargetContext(),LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }
    @Test public void portal()throws Exception{
        AppContainer.REPOSITORY.personnelLogin("staff@example.com",-1,true);
        assertTrue(AppContainer.REPOSITORY.isStaff());
        assertTrue(calls.contains("POST /api/auth/dev-login"));
        for(int i=0;i<100;i++){
            boolean[] ready={false};
            runner.runOnMainSync(()->{
                for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                    if(a instanceof StaffActivity&&find(a.getWindow().getDecorView(),"Thông báo")!=null)ready[0]=true;
            });
            if(ready[0]){capture("home");return;}
            SystemClock.sleep(100);
        }
        fail("Missing staff home");
    }
    @Test public void shifts()throws Exception{
        open("Ca của tôi");waitFor("/api/shifts/mine","Danh sách");
        js("[...document.querySelectorAll('button')].find(b=>b.textContent.trim()==='Danh sách')?.click()");
        waitFor("/api/shifts/mine","Nhận ca");capture("shifts");
        js("[...document.querySelectorAll('button')].find(b=>b.textContent==='Nhận ca'&&!b.disabled)?.click()");
        waitFor("POST /api/shifts/3/accept","Đã nhận ca");
    }
    @Test public void sale()throws Exception{
        open("Bán hàng");waitFor("/api/v1/store/products","Nước suối");capture("store");
        js("document.querySelector('.store-card button')?.click()");
        SystemClock.sleep(300);
        js("[...document.querySelectorAll('button')].find(b=>b.textContent.trim()==='Tạo đơn')?.click()");
        waitFor("/api/v1/commerce/goods-orders/12","TK-12");
        assertNotNull(cartKey);assertEquals(2,cart.getJSONArray("items").getJSONObject(0).getInt("productId"));
    }
    @Test public void orders()throws Exception{open("Xử lý đơn hàng");waitFor("/api/v1/commerce/goods-orders","đơn");}
    @Test public void stock()throws Exception{open("Kho & vật tư");waitFor("/api/stock/products","Kiểm kê");capture("stock");}
    @Test public void exceptions()throws Exception{open("Ngoại lệ vận hành");waitFor("/api/issue-workflow/cases","Báo ngoại lệ");}
    @Test public void issues()throws Exception{open("Sự cố");waitFor("/api/ticket-aftercare/inbox","Sự cố");capture("issue");}
    @Test public void revenue()throws Exception{open("Thống kê doanh số");waitFor("/api/v1/revenue/daily","Thu ròng");capture("revenue");}
    @Test public void report()throws Exception{
        open("Báo cáo tổng hợp");waitFor("/api/v1/sport-centers","Cơ sở Đông");
        js("document.querySelector('form button')?.click()");waitFor("/api/v1/business-reports","In báo cáo");
    }
    @Test public void notifications()throws Exception{open("Thông báo");waitFor("/api/notifications","Thông báo ca mới");}
}


