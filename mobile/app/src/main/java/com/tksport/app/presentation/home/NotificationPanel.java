package com.tksport.app.presentation.home;

import android.content.Intent;
import android.view.View;
import android.widget.*;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.tksport.app.R;
import com.tksport.app.presentation.common.PanelStyle;
import com.tksport.app.data.repository.CommunityRepository;
import com.tksport.app.di.AppContainer;
import com.tksport.app.domain.repository.ApiException;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import static com.tksport.app.domain.model.TicketRules.*;

final class NotificationPanel {
    private final MainActivity screen;
    private final Consumer<Intent> launch;
    private final Runnable unauthorized;
    private final CommunityRepository repo=new CommunityRepository(AppContainer.API);
    private final ExecutorService stream=Executors.newSingleThreadExecutor();
    private Future<?> watcher;
    private final LinearLayout list;
    private final TextView network;
    private final CheckBox unread;
    private final View all;
    private JSONObject latest;
    private boolean marking;
    private volatile int version;

    NotificationPanel(MainActivity screen,Consumer<Intent> launch,Runnable unauthorized){
        this.screen=screen;this.launch=launch;this.unauthorized=unauthorized;
        list=screen.findViewById(R.id.notification_list);
        network=screen.findViewById(R.id.notice_network);
        unread=screen.findViewById(R.id.only_unread);
        all=screen.findViewById(R.id.read_all);
        all.setEnabled(false);
        all.setOnClickListener(v->mark(0,null));
        unread.setOnCheckedChangeListener((v,c)->render());
    }

    void start(){
        if(watcher!=null)return;
        int token=++version;
        watcher=stream.submit(()->{
            while(token==version&&!Thread.currentThread().isInterrupted()){
                try {
                    AppContainer.API.watchNotifications(page->screen.runOnUiThread(()->{
                        if(token==version)apply(page);
                    }));
                } catch(Exception failure) {
                    if(token!=version)return;
                    if(failure instanceof ApiException&&((ApiException)failure).status==401){
                        screen.runOnUiThread(()->{if(token==version)unauthorized.run();});
                        return;
                    }
                    screen.runOnUiThread(()->{if(token==version)network.setText(R.string.offline_notice);});
                }
                if(token!=version)return;
                try{Thread.sleep(3000);}catch(InterruptedException ended){return;}
            }
        });
    }
    void stop(){
        version++;
        if(watcher!=null)watcher.cancel(true);
        watcher=null;
        marking=false;
    }
    void close(){stop();stream.shutdownNow();}

    void apply(JSONObject page){
        network.setText("");
        latest=page;
        render();
    }
    private void mark(long id,JSONObject target){
        if(marking)return;
        marking=true;
        int token=version;
        AppContainer.IO.execute(()->{
            try {
                repo.mark(id);
                JSONObject page=repo.notifications();
                screen.runOnUiThread(()->{
                    if(token!=version)return;
                    marking=false;apply(page);
                    if(target!=null)open(target);
                });
            }catch(Exception failure){
                screen.runOnUiThread(()->{
                    if(token!=version)return;
                    marking=false;
                    if(failure instanceof ApiException&&((ApiException)failure).status==401)unauthorized.run();
                    else network.setText(failure.getMessage());
                });
            }
        });
    }

    private void open(JSONObject item){
        String type=norm(item,"referenceType");
        long id=item.optLong("referenceId");
        Intent next;
        if(type.startsWith("goods_"))next=new Intent(screen,ShopActivity.class).putExtra("mode",id>0?"order":"orders").putExtra("id",id);
        else if(type.equals("ticket_staff_reply")&&id>0)next=new Intent(screen,SupportActivity.class).putExtra("ticket",id);
        else if(type.startsWith("ticket_"))next=new Intent(screen,TicketActivity.class).putExtra("ticket",id);
        else if(type.equals("session_invitation"))next=CommunityActivity.intent(screen,"invitations",0,"");
        else if(type.equals("friend_request"))next=CommunityActivity.intent(screen,"requests",0,"");
        else if(type.equals("friend_accepted")||type.equals("chat_message"))next=CommunityActivity.intent(screen,"friends",0,"");
        else if(type.contains("skill")||type.contains("assessment"))next=new Intent(screen,com.tksport.app.presentation.profile.SkillActivity.class);
        else if(type.equals("session")&&id>0)next=new Intent(screen,BookingActivity.class).putExtra("session",id);
        else next=new Intent(screen,TicketActivity.class);
        launch.accept(next);
    }

    private void render(){
        if(latest==null)return;
        JSONArray items=latest.optJSONArray("items");
        if(items==null)return;
        list.removeAllViews();
        int count=latest.optInt("unread");
        all.setEnabled(count>0);
        BottomNavigationView nav=screen.findViewById(R.id.bottom_navigation);
        if(count>0)nav.getOrCreateBadge(R.id.nav_notifications).setNumber(count);
        else nav.removeBadge(R.id.nav_notifications);
        for(int i=0;i<items.length();i++){
            JSONObject row=items.optJSONObject(i);
            if(row==null||row.optLong("id")<=0)continue;
            boolean seen="read".equals(norm(row,"status"));
            if(seen&&unread.isChecked())continue;
            View card=screen.getLayoutInflater().inflate(R.layout.item_notification_card,list,false);
            TextView title=card.findViewById(R.id.notification_title);
            title.setText(field(row,"title"));
            title.setTypeface(null,seen?android.graphics.Typeface.NORMAL:android.graphics.Typeface.BOLD);
            ((TextView)card.findViewById(R.id.notification_status)).setText(seen?R.string.api_read_done:R.string.ui_unread);
            if(seen) {
                TextView status=card.findViewById(R.id.notification_status);
                status.setBackgroundResource(R.drawable.bg_field);
                status.setTextColor(screen.getColor(R.color.tk_muted));
                status.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_done,0,0,0);
            }
            card.findViewById(R.id.notification_time).setVisibility(View.GONE);
            card.findViewById(R.id.notification_body).setVisibility(View.GONE);
            View read=card.findViewById(R.id.notification_read);
            read.setVisibility(seen?View.GONE:View.VISIBLE);
            read.setOnClickListener(v->mark(row.optLong("id"),null));
            card.setOnClickListener(v->{if(seen)open(row);else mark(row.optLong("id"),row);});
            list.addView(card);
        }
        if(list.getChildCount()==0){
            TextView empty=new TextView(screen);
            PanelStyle.empty(empty,R.drawable.ic_nav_notifications);
            empty.setText(unread.isChecked()?R.string.none_unread:R.string.none_notices);
            list.addView(empty);
        }
    }
}
