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
    String title(){return "Email thông báo";}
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
            line(box,status,0);
            if(email.optBoolean("canRetry"))button(box,"Gửi lại email",()->
                confirm("Gửi lại email “"+field(email,"title")+"”?",()->repo.retry(email.getLong("id"))));
        }
    }
}
