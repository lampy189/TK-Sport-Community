package com.tksport.app.presentation.home;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.widget.LinearLayout;
import com.google.android.material.button.MaterialButton;
import com.tksport.app.R;

public final class ManagerActivity extends StaffActivity {
    // Indices correspond to managerPages in staff-ui/main.jsx.
    static final String[] PAGES={"Tổng quan vận hành","Quản lý buổi chơi","Chia ca","Điểm danh","Vé giờ lẻ",
        "Cơ sở & sân","Phê duyệt nhân sự","Ngoại lệ trình độ","Khiếu nại đánh giá","Sự cố","Đổi & hoàn vé",
        "Thanh toán","Ngoại lệ vận hành","Kho & vật tư","Chính sách & giá","Thống kê doanh số","Báo cáo tổng hợp","Thông báo"};
    private static final String[] GROUPS={"Lịch và vé","Cơ sở và nhân sự","Kỹ năng","Hỗ trợ người chơi",
        "Đối soát","Kho và giá","Báo cáo"};
    private static final int[] START={1,5,7,9,11,13,15};
    private static final int[] ICONS={R.drawable.ic_nav_home,R.drawable.ic_nav_sessions,R.drawable.ic_people,
        R.drawable.ic_done,R.drawable.ic_ticket,R.drawable.ic_court,R.drawable.ic_people,R.drawable.ic_level,
        R.drawable.ic_chat,R.drawable.ic_tune,R.drawable.ic_ticket,R.drawable.ic_receipt,R.drawable.ic_clip,
        R.drawable.ic_nav_shop,R.drawable.ic_pencil,R.drawable.ic_level,R.drawable.ic_clip,R.drawable.ic_nav_notifications};
    @Override String role(){return "Manager";}
    @Override String title(){return "Bàn quản lý";}
    private void open(int pageId){
        startActivity(new Intent(this,StaffModuleActivity.class).putExtra("manager",true).putExtra("page",pageId));
    }
    @Override void menu(LinearLayout header){
        button(header,PAGES[0],()->open(0)).setIconResource(ICONS[0]);
        MaterialButton inbox=button(header,PAGES[17],()->open(17));
        style(inbox,17);
        int group=0;
        for(int i=1;i<17;i+=2){
            if(group<START.length&&START[group]==i)line(page,GROUPS[group++],0);
            LinearLayout row=new LinearLayout(this);
            page.addView(row,-1,-2);
            for(int j=i;j<i+2;j++){
                int index=j;
                MaterialButton item=button(row,PAGES[j],()->open(index));
                style(item,index);
                item.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_TOP);
                item.setPadding(dp(4),dp(6),dp(4),dp(6));
                item.setMinHeight(dp(82));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
                lp.setMargins(dp(3),0,dp(3),0);item.setLayoutParams(lp);
            }
        }
    }
    private void style(MaterialButton button,int index){
        button.setIconResource(ICONS[index]);
        button.setBackgroundTintList(ColorStateList.valueOf(getColor(R.color.tk_primary_container)));
        button.setTextColor(getColor(R.color.tk_on_primary_container));
        button.setIconTint(ColorStateList.valueOf(getColor(R.color.tk_on_primary_container)));
    }
}
