package com.tksport.app.presentation.home;

import android.content.Intent;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.tksport.app.R;
import com.tksport.app.di.AppContainer;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.data.repository.CommunityRepository;
import com.tksport.app.domain.repository.ApiException;
import org.json.*;
import java.util.function.Consumer;

final class WorkNotices {
    private final AppCompatActivity screen;
    private final Runnable open;
    private final Consumer<JSONObject> update;
    private TextView bell;
    private MaterialButton mark;
    private boolean saving;
    private int count;
    private final CommunityRepository repo=new CommunityRepository(AppContainer.API);

    static Intent inbox(AppCompatActivity screen,String role){
        if("Referee".equals(role))return new Intent(screen,RefereeActivity.class).putExtra("mode",7);
        boolean manager="Manager".equals(role),owner="Owner".equals(role);
        int size=owner?OwnerActivity.PAGES.length:manager?ManagerActivity.PAGES.length:StaffActivity.PAGES.length;
        return new Intent(screen,StaffModuleActivity.class).putExtra("page",size-1)
            .putExtra("manager",manager).putExtra("owner",owner);
    }
    WorkNotices(AppCompatActivity screen,MaterialToolbar bar,String role,boolean inbox,Consumer<JSONObject> update){
        this.screen=screen;this.update=update;
        open=()->screen.startActivity(inbox(screen,role));
        if(inbox){
            LinearLayout actions=new LinearLayout(screen);
            int pad=Math.round(8*screen.getResources().getDisplayMetrics().density);
            actions.setPadding(pad,0,pad,0);
            mark=action(actions,"Đọc tất cả",this::markAll);
            mark.setEnabled(false);
            action(actions,"Email và thiết bị",this::settings);
            ViewGroup root=(ViewGroup)bar.getParent();
            root.addView(actions,root.indexOfChild(bar)+1,new LinearLayout.LayoutParams(-1,-2));
        }else{
            bell=new TextView(screen);
            bell.setTextColor(screen.getColor(R.color.tk_on_primary_container));
            bell.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_nav_notifications,0,0,0);
            bell.setGravity(Gravity.CENTER);
            int pad=Math.round(12*screen.getResources().getDisplayMetrics().density);
            bell.setPadding(pad,pad,pad,pad);bell.setMinHeight(pad*4);
            bell.setContentDescription("Mở thông báo");
            bell.setOnClickListener(v->open.run());
            bar.getMenu().add("Hộp thông báo").setActionView(bell).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            bar.getMenu().add("Email và thông báo đẩy").setOnMenuItemClickListener(item->{settings();return true;});
        }
        new NoticeFeed(screen,this::apply,inbox?null:open,this::expired,()->{
            if(bell!=null)bell.setContentDescription("Thông báo · Chưa kết nối");
            if(mark!=null&&!saving)mark.setEnabled(true);
        });
    }
    private MaterialButton action(LinearLayout row,String label,Runnable run){
        MaterialButton b=new MaterialButton(screen);
        b.setText(label);b.setTextSize(13);
        b.setPadding(4,0,4,0);b.setOnClickListener(v->run.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        lp.setMargins(6,0,6,0);row.addView(b,lp);return b;
    }
    private void settings(){screen.startActivity(new Intent(screen,DeliveryActivity.class));}
    private void expired(){
        SportMessagingService.signOut(screen);
        screen.startActivity(new Intent(screen,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }
    private void apply(JSONObject snapshot){
        JSONArray items=snapshot.optJSONArray("items");
        int unread=0;
        if(items!=null)for(int i=0;i<items.length();i++){
            JSONObject row=items.optJSONObject(i);
            if(row!=null&&"unread".equalsIgnoreCase(row.optString("status")))unread++;
        }
        count=snapshot.optInt("unread",unread);
        if(bell!=null){
            bell.setText(count<=0?"":count>99?"99+":String.valueOf(count));
            bell.setContentDescription("Mở thông báo · "+count+" chưa đọc");
        }
        if(mark!=null){
            mark.setText(count>0?"Đọc tất cả ("+count+")":"Đọc tất cả");
            mark.setEnabled(!saving&&count>0);
        }
        if(update!=null)update.accept(snapshot);
    }
    private void markAll(){
        if(saving)return;
        saving=true;mark.setEnabled(false);
        AppContainer.IO.execute(()->{
            try{
                repo.mark(0);
                JSONObject latest=repo.notifications();
                screen.runOnUiThread(()->{
                    if(screen.isDestroyed()||screen.isFinishing())return;
                    saving=false;apply(latest);
                    Toast.makeText(screen,"Đã đánh dấu tất cả là đã đọc.",Toast.LENGTH_SHORT).show();
                });
            }catch(Exception e){
                screen.runOnUiThread(()->{
                    if(screen.isDestroyed()||screen.isFinishing())return;
                    saving=false;mark.setEnabled(true);
                    if(e instanceof ApiException&&((ApiException)e).status==401)expired();
                    else Toast.makeText(screen,"Không cập nhật được thông báo. Hãy thử lại.",Toast.LENGTH_LONG).show();
                });
            }
        });
    }
}
