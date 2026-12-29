package com.tksport.app.presentation.home;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.widget.LinearLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.tksport.app.R;
import com.tksport.app.di.AppContainer;
import com.tksport.app.presentation.auth.LoginActivity;
import org.json.JSONObject;

public class StaffActivity extends PlayerPage {
    static final String[] PAGES={"Ca của tôi","Bán hàng","Xử lý đơn hàng","Kho & vật tư",
        "Ngoại lệ vận hành","Sự cố","Thống kê doanh số","Báo cáo tổng hợp","Thông báo"};
    private static final int[] ICONS={R.drawable.ic_nav_sessions,R.drawable.ic_nav_shop,R.drawable.ic_receipt,
        R.drawable.ic_clip,R.drawable.ic_tune,R.drawable.ic_chat,R.drawable.ic_level,R.drawable.ic_pencil,R.drawable.ic_nav_notifications};
    String role(){return "Staff";}
    @Override String title(){return "Bàn nhân viên";}
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        MaterialToolbar bar=findViewById(R.id.ticket_toolbar);
        bar.setNavigationIcon(null);
        new WorkNotices(this,bar,role(),false,null);
        findViewById(R.id.ticket_refresh).setVisibility(android.view.View.GONE);
        bar.getMenu().add("Tải lại").setIcon(R.drawable.ic_refresh)
            .setShowAsActionFlags(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
            .setOnMenuItemClickListener(item->{if(!busy)load();return true;});
        model.state.observe(this,state->{
            if(state!=null)notice.setVisibility(state.error==null?android.view.View.GONE:android.view.View.VISIBLE);
        });
        bar.getMenu().add("Đăng xuất").setOnMenuItemClickListener(item->{
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setMessage("Đăng xuất tài khoản?").setNegativeButton("Ở lại",null)
                .setPositiveButton("Đăng xuất",(d,w)->model.run("logout",()->{
                SportMessagingService.signOut(getApplicationContext());
                try{AppContainer.REPOSITORY.logout();}catch(Exception ignored){}
                return "logout";
            })).show();return true;
        });
    }
    @Override Object fetch()throws Exception{
        JSONObject me=AppContainer.REPOSITORY.mobileAccount();
        if(!role().equalsIgnoreCase(me.optString("role")))
            throw new IllegalStateException("Tài khoản không đúng vai trò.");
        return loadCenter(me);
    }
    JSONObject loadCenter(JSONObject me)throws Exception{
        long id=me.optLong("selectedVenueId",me.optLong("venueId"));
        if(id>0){
            me.put("center","Cơ sở #"+id);
            try{
                for(com.tksport.app.domain.model.ApiModels.Center center:AppContainer.REPOSITORY.centers())
                    if(center.id==id)me.put("center",center.name);
            }catch(java.io.IOException ignored){}
        }
        return me;
    }
    @Override void render(Object data){
        if("logout".equals(data)){
            startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();return;
        }
        JSONObject me=(JSONObject)data;
        LinearLayout header=card();
        line(header,"Chào "+me.optString("fullName"),R.drawable.ic_people);
        centerHeader(header,me);
        menu(header);
        if(getIntent().getBooleanExtra("push",false)){
            getIntent().removeExtra("push");
            startActivity(WorkNotices.inbox(this,role()));
        }
    }
    void centerHeader(LinearLayout header,JSONObject me){
        line(header,me.optString("center",me.optString("email")),0);
    }
    void menu(LinearLayout header){
        LinearLayout row=header;
        for(int i=0;i<PAGES.length;i++){
            if(i%2==1){row=new LinearLayout(this);page.addView(row,-1,-2);}
            int target=i;
            MaterialButton b=button(row,PAGES[i],()->startActivity(new Intent(this,StaffModuleActivity.class).putExtra("page",target)));
            b.setIconResource(ICONS[i]);
            if(i==0)continue;
            b.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.tk_primary_container)));
            b.setTextColor(getColor(R.color.tk_on_primary_container));
            b.setIconTint(ColorStateList.valueOf(getColor(R.color.tk_on_primary_container)));
            b.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_TOP);
            b.setPadding(dp(3),dp(5),dp(3),dp(5));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(80),1);
            lp.setMargins(dp(3),0,dp(3),0);b.setLayoutParams(lp);
        }
    }
}
