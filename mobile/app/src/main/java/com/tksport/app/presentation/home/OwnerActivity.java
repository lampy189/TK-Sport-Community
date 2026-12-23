package com.tksport.app.presentation.home;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.widget.LinearLayout;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tksport.app.R;
import com.tksport.app.di.AppContainer;
import com.tksport.app.domain.model.ApiModels.Center;
import org.json.JSONArray;
import org.json.JSONObject;

public final class OwnerActivity extends StaffActivity {
    static final String[] PAGES={"Kinh doanh","Báo cáo tổng hợp","Cơ sở, sân và nhân sự","Đổi & hoàn vé",
        "Ngoại lệ vận hành","Sự cố","Chính sách & giá","Bổ nhiệm quản lý","Phê duyệt","Thông báo"};
    private static final int[] ICONS={R.drawable.ic_level,R.drawable.ic_clip,R.drawable.ic_court,
        R.drawable.ic_ticket,R.drawable.ic_tune,R.drawable.ic_chat,R.drawable.ic_receipt,
        R.drawable.ic_people,R.drawable.ic_done,R.drawable.ic_nav_notifications};

    @Override String role(){return "Owner";}
    @Override String title(){return "Chủ sân";}
    @Override JSONObject loadCenter(JSONObject me)throws Exception{
        long current=me.optLong("selectedVenueId");
        JSONArray ids=new JSONArray().put(0), names=new JSONArray().put("Toàn chuỗi");
        me.put("center",current==0?"Toàn chuỗi":"Cơ sở #"+current);
        if(me.optBoolean("centerSelectionEnabled")){
            for(Center c:AppContainer.REPOSITORY.centers()){
                ids.put(c.id);names.put(c.name);
                if(c.id==current)me.put("center",c.name);
            }
        }
        return me.put("ids",ids).put("names",names);
    }
    @Override void centerHeader(LinearLayout header,JSONObject me){
        JSONArray ids=me.optJSONArray("ids"),names=me.optJSONArray("names");
        if(ids.length()<2){super.centerHeader(header,me);return;}
        String[] labels=new String[ids.length()];
        int selected=-1;
        for(int i=0;i<labels.length;i++){
            labels[i]=names.optString(i);
            if(ids.optLong(i)==me.optLong("selectedVenueId"))selected=i;
        }
        int current=selected;
        MaterialButton scope=button(header,me.optString("center")+" ▾",()->
            new MaterialAlertDialogBuilder(this).setTitle("Phạm vi làm việc")
                .setSingleChoiceItems(labels,current,(dialog,index)->{
                    dialog.dismiss();
                    if(index!=current&&!busy)model.run("change",()->AppContainer.REPOSITORY.selectOwnerCenter(ids.getLong(index)));
                }).setNegativeButton("Hủy",null).show());
        scope.setIconResource(R.drawable.ic_pin);
        soft(scope);
    }
    private void soft(MaterialButton b){
        b.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.tk_primary_container)));
        b.setTextColor(getColor(R.color.tk_on_primary_container));
        b.setIconTint(ColorStateList.valueOf(getColor(R.color.tk_on_primary_container)));
    }
    @Override void menu(LinearLayout header){
        int[] order={0,1,8,9,2,7,6,4,3,5};
        String[] groups={"Kết quả kinh doanh","Cần xử lý","Cơ sở và đội ngũ","Chính sách và ngoại lệ","Hỗ trợ người chơi"};
        for(int i=0;i<order.length;i+=2){
            line(page,groups[i/2],0);
            LinearLayout row=new LinearLayout(this);
            page.addView(row,-1,-2);
            for(int j=i;j<i+2;j++){
                int target=order[j];
                MaterialButton item=button(row,PAGES[target],()->startActivity(
                    new Intent(this,StaffModuleActivity.class).putExtra("owner",true).putExtra("page",target)));
                if(target!=0)soft(item);
                item.setIconResource(ICONS[target]);
                item.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_TOP);
                item.setPadding(dp(4),dp(6),dp(4),dp(6));
                item.setMinHeight(dp(84));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
                lp.setMargins(dp(3),0,dp(3),0);item.setLayoutParams(lp);
            }
        }
    }
}
