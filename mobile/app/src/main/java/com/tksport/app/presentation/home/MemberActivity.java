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

public final class MemberActivity extends PlayerPage {
    private final CommunityRepository community=new CommunityRepository(AppContainer.API);
    private long player(){return getIntent().getLongExtra("player",0);}
    String title(){return "Hồ sơ công khai";}
    Object fetch() throws Exception {return repo.profile(player());}
    void render(Object data){
        JSONObject p=(JSONObject)data;
        long id=player(), friendship=p.optLong("friendshipId");
        String name=field(p,"fullName");
        LinearLayout box=card();
        ImageView avatar=new ImageView(this);
        avatar.setImageResource(R.drawable.ic_player_avatar);
        box.addView(avatar,-1,dp(84));
        String path=field(p,"avatarUrl");
        if(!path.isEmpty())AppContainer.IMAGES.execute(()->{
            try{
                byte[] bytes=AppContainer.API.avatar(path);
                android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
                opts.inJustDecodeBounds=true;
                android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
                opts.inJustDecodeBounds=false;
                opts.inSampleSize=1;
                while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>512)opts.inSampleSize*=2;
                android.graphics.Bitmap image=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
                if(image!=null)avatar.post(()->avatar.setImageBitmap(image));
            }catch(Exception ignored){ /* Keep the local avatar when offline. */ }
        });
        line(box,name+" · #"+id,R.drawable.ic_people);
        String gender=norm(p,"gender");
        if(!gender.isEmpty())line(box,"Giới tính: "+("male".equals(gender)?"Nam":"female".equals(gender)?"Nữ":"Khác"),0);
        if(!p.isNull("dateOfBirth"))line(box,"Ngày sinh: "+DisplayTime.date(field(p,"dateOfBirth")),0);
        if(!field(p,"bio").isEmpty())line(box,field(p,"bio"),0);
        if(GuestAccess.active(this)){
            button(box,getString(R.string.guest_sign_in_friend),()->GuestAccess.login(this));
        }else if(!p.optBoolean("isMe"))switch(norm(p,"friendshipStatus")){
            case "accepted":
                button(box,"Nhắn tin",()->startActivity(CommunityActivity.intent(this,"chat",id,name)));
                button(box,"Mời chơi",()->startActivity(CommunityActivity.intent(this,"eligible",id,name)));
                button(box,"Hủy kết bạn",()->confirm("Hủy kết bạn với "+name+"?",()->community.remove(id)));break;
            case "pendingreceived":
                button(box,"Chấp nhận",()->model.run("change",()->community.respond(friendship,true)));
                button(box,"Từ chối",()->confirm("Từ chối yêu cầu?",()->community.respond(friendship,false)));break;
            case "pendingsent":line(box,"Đã gửi yêu cầu kết bạn",0);break;
            case "none":button(box,"Kết bạn",()->confirm("Kết bạn với "+name+"?",()->community.connect(id)));break;
        }
        LinearLayout sport=card();
        line(sport,"Trình độ theo môn",R.drawable.ic_level);
        JSONArray profiles=p.optJSONArray("sportProfiles");
        if(profiles!=null)for(int i=0;i<profiles.length();i++){
            JSONObject row=profiles.optJSONObject(i);
            if(row!=null)line(sport,field(row,"sportName")+" · "+SkillRepository.score(row.optInt("currentScore",-1))
                    +" "+field(row,"currentBand"),0);
        }
        LinearLayout history=card();
        line(history,"Đánh giá gần đây",R.drawable.ic_nav_sessions);
        JSONArray rows=p.optJSONArray("recentRatingHistory");
        if(rows==null||rows.length()==0)line(history,"Chưa có đánh giá công khai.",0);
        else for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row!=null)line(history,field(row,"sportName")+" · "+DisplayTime.date(field(row,"sessionDate"))
                    +" "+field(row,"courtName")+"\n"+SkillRepository.score(row.optInt("oldScore",-1))
                    +" → "+SkillRepository.score(row.optInt("newScore",-1))+" "+field(row,"newBand"),0);
        }
    }
}
