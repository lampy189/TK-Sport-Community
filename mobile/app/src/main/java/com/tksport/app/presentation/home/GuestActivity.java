package com.tksport.app.presentation.home;

import android.os.Bundle;
import android.widget.*;
import com.google.android.material.button.MaterialButton;
import com.tksport.app.R;
import com.tksport.app.domain.model.DisplayTime;
import java.text.NumberFormat;
import java.util.*;
import org.json.*;
import static com.tksport.app.domain.model.TicketRules.*;

public final class GuestActivity extends PlayerPage {
    @Override String title(){return getString(R.string.guest_title);}
    @Override Object fetch() throws Exception {return repo.featured();}

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        render(new JSONArray());
    }

    private void photo(LinearLayout box,int asset,int height){
        ImageView image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setImageResource(asset);
        image.setBackgroundResource(R.drawable.bg_mint);
        image.setClipToOutline(true);
        if(asset==R.drawable.guest_hero){
            image.setAdjustViewBounds(true);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setMaxHeight(dp(238));
            box.addView(image,-1,-2);
        }else box.addView(image,-1,dp(height));
    }
    private void browse(int sport,boolean late){
        startActivity(GuestAccess.to(this,ScheduleActivity.class).putExtra("sport",sport).putExtra("late",late));
    }

    @Override void render(Object data){
        LinearLayout intro=card();
        photo(intro,R.drawable.guest_hero,136);
        TextView headline=line(intro,getString(R.string.guest_tagline),0);
        headline.setTextAppearance(R.style.TextAppearance_TKSport_Title);
        headline.setTextSize(21);
        line(intro,getString(R.string.guest_info),0);
        MaterialButton browse=button(intro,getString(R.string.home_browse),()->browse(0,false));
        browse.setId(R.id.open_week);
        browse.setIconResource(R.drawable.ic_nav_sessions);
        LinearLayout actions=new LinearLayout(this);
        intro.addView(actions);
        MaterialButton late=button(actions,getString(R.string.open_late),()->browse(0,true));
        late.setId(R.id.open_late);
        MaterialButton courts=button(actions,getString(R.string.courts_title),()->
                startActivity(GuestAccess.to(this,BookingActivity.class)));
        courts.setId(R.id.quick_court);
        for(MaterialButton action:new MaterialButton[]{late,courts}){
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
            params.setMargins(dp(2),0,dp(2),0);
            action.setLayoutParams(params);
            action.setPaddingRelative(dp(4),dp(6),dp(4),dp(6));
            action.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.tk_primary_container)));
            action.setTextColor(getColor(R.color.tk_on_primary_container));
        }
        LinearLayout sports=new LinearLayout(this);
        page.addView(sports,-1,-2);
        for(int i=1;i<=2;i++){
            int sport=i;
            LinearLayout box=new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams col=new LinearLayout.LayoutParams(0,-2,1);
            col.setMargins(dp(3),0,dp(3),dp(10));
            sports.addView(box,col);
            photo(box,i==1?R.drawable.guest_badminton:R.drawable.guest_pickleball,94);
            MaterialButton link=button(box,getString(i==1?R.string.sport_badminton:R.string.sport_pickleball),()->browse(sport,false));
            link.setId(i==1?R.id.filter_badminton:R.id.filter_pickleball);
            link.setPaddingRelative(dp(4),dp(6),dp(4),dp(6));
            box.setOnClickListener(v->browse(sport,false));
        }
        JSONArray rows=(JSONArray)data;
        List<JSONObject> available=new ArrayList<>();
        long now=System.currentTimeMillis();
        for(int i=0;i<rows.length();i++){
            JSONObject s=rows.optJSONObject(i);
            if(s!=null&&s.optLong("id")>0&&s.optInt("availableSlots")>0&&session(s,"startTime")>now)available.add(s);
        }
        available.sort(Comparator.comparingLong(s->session(s,"startTime")));
        if(!available.isEmpty())line(page,getString(R.string.guest_featured),R.drawable.ic_ticket);
        for(JSONObject s:available.subList(0,Math.min(available.size(),3))){
            LinearLayout box=card();
            line(box,field(s,"sportName")+" · "+field(s,"courtName"),R.drawable.ic_court);
            String price=NumberFormat.getIntegerInstance(new Locale("vi","VN")).format(s.optLong("priceVnd"))+" đ";
            line(box,field(s,"venueName")+"\n"+DisplayTime.date(field(s,"sessionDate"))+" · "+field(s,"timeLabel")
                +"\n"+price+" · Còn "+s.optInt("availableSlots")+" chỗ  "+field(s,"band"),0);
            button(box,getString(R.string.ui_secondary),()->startActivity(GuestAccess.to(this,BookingActivity.class)
                    .putExtra("session",s.optLong("id"))));
        }
        LinearLayout community=card();
        photo(community,R.drawable.guest_community,112);
        line(community,getString(R.string.community),R.drawable.ic_people);
        line(community,getString(R.string.guest_community),0);
        button(community,"Kết nối cùng TK Sport",()->GuestAccess.login(this));
        button(community,getString(R.string.assistant_title),()->startActivity(GuestAccess.to(this,SupportActivity.class)))
                .setId(R.id.open_ai);
    }
}
