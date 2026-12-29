package com.tksport.app.presentation.home;

import android.content.Intent;
import android.os.*;
import android.widget.*;
import com.tksport.app.R;
import com.tksport.app.data.repository.*;
import com.tksport.app.di.AppContainer;
import com.tksport.app.domain.model.DisplayTime;
import java.util.*;
import org.json.*;
import static com.tksport.app.domain.model.TicketRules.*;

public final class DeliveryActivity extends PlayerPage {
    private PushSettings push;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout root=findViewById(R.id.ticket_root);
        LinearLayout controls=new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(dp(16),dp(6),dp(16),dp(6));
        root.addView(controls,1,new LinearLayout.LayoutParams(-1,-2));
        com.google.android.material.button.MaterialButton toggle=button(controls,"",()->{});
        toggle.setId(R.id.push_toggle);
        push=new PushSettings(this,toggle);
        if(!SportMessagingService.ready(this)){
            line(controls,getString(R.string.push_missing),0);
            toggle.setVisibility(android.view.View.GONE);
        }else{
            button(controls,"Cài đặt thông báo Android",()->{
                Intent settings=new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:"+getPackageName()));
                startActivity(settings);
            });
        }
        line(controls,"Lịch sử gửi email",R.drawable.ic_mail);
    }
    @Override protected void onResume(){super.onResume();push.update();}
    String title(){return "Email và thông báo đẩy";}
    Object fetch() throws Exception {return repo.email();}
    void render(Object data){
        JSONArray rows=(JSONArray)data;
        if(rows.length()==0)line(card(),"Chưa có email thông báo.",R.drawable.ic_mail);
        for(int i=0;i<rows.length();i++){
            JSONObject email=rows.optJSONObject(i);
            if(email==null)continue;
            LinearLayout box=card();
            line(box,field(email,"title"),R.drawable.ic_mail);
            String state=norm(email,"status");
            String status;
            switch(state){
                case "sent":status="Máy chủ thư đã nhận";break;
                case "pending":status="Đang chờ gửi";break;
                case "failed":status="Gửi thất bại";break;
                case "suppressed":status="Đã ngừng gửi";break;
                default:status=state.startsWith("retry")?"Đang thử gửi lại":state;
            }
            long ref=email.optLong("referenceId");
            line(box,status+(ref>0?" · #"+ref:""),0);
            if(email.optBoolean("canRetry"))button(box,"Gửi lại email",()->
                confirm("Gửi lại email “"+field(email,"title")+"”?",()->repo.retry(email.getLong("id"))));
        }
    }
}
