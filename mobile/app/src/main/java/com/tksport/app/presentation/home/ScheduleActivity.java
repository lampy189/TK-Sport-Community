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

import java.text.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.button.MaterialButton;

public final class ScheduleActivity extends PlayerPage {
    private final TimeZone zone=TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
    private final Calendar monday=Calendar.getInstance(zone);
    private int sport;
    private boolean guest;
    private int dayFilter=-1;
    private boolean socialOnly;
    private long slot;
    private boolean eligible,late,grid;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final Runnable refresh=new Runnable(){
        public void run(){if(late){if(!busy)load();timer.postDelayed(this,15000);}}
    };
    @Override protected void onCreate(Bundle saved){
        guest=GuestAccess.active(this);
        sport=getIntent().getIntExtra("sport",0);
        late=getIntent().getBooleanExtra("late",false);
        monday.add(Calendar.DATE,-((monday.get(Calendar.DAY_OF_WEEK)+5)%7));
        if(saved!=null){
            monday.setTimeInMillis(saved.getLong("week"));
            dayFilter=saved.getInt("dayFilter",-1);
            socialOnly=saved.getBoolean("socialOnly");
            grid=saved.getBoolean("grid");
            sport=saved.getInt("sport");slot=saved.getLong("slot");eligible=saved.getBoolean("eligible");
        }
        super.onCreate(saved);
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putInt("dayFilter",dayFilter);
        out.putBoolean("socialOnly",socialOnly);
        out.putBoolean("grid",grid);
        out.putLong("week",monday.getTimeInMillis());out.putInt("sport",sport);
        out.putLong("slot",slot);out.putBoolean("eligible",eligible);super.onSaveInstanceState(out);
    }
    @Override protected void onResume(){super.onResume();if(late)timer.postDelayed(refresh,15000);}
    @Override protected void onPause(){timer.removeCallbacks(refresh);super.onPause();}
    String title(){return late?"Vé giờ lẻ":"Lịch tuần";}
    private String today(){
        SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);
        fmt.setTimeZone(zone);return fmt.format(new Date());
    }
    private String date(int offset){
        Calendar day=(Calendar)monday.clone();
        day.add(Calendar.DATE,offset);
        SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);
        fmt.setTimeZone(zone);
        return fmt.format(day.getTime());
    }
    Object fetch() throws Exception {
        if(late)return repo.offers(0);
        return new JSONArray[]{repo.slots(),repo.week(date(0),date(6))};
    }
    private void open(long session){
        startActivityForResult(GuestAccess.to(this,BookingActivity.class).putExtra("session",session).putExtra("late",late),1);
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(result==RESULT_OK && data!=null){setResult(result,data);finish();}
        else load();
    }
    private LinearLayout row(){
        LinearLayout row=new LinearLayout(this);
        page.addView(row,-1,-2);
        return row;
    }
    private void choice(LinearLayout parent,String label,Runnable click){
        MaterialButton b=button(parent,label,click);
        if(guest){
            b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.tk_primary_container)));
            b.setTextColor(getColor(R.color.tk_on_primary_container));
        }
        b.setPaddingRelative(dp(4),dp(6),dp(4),dp(6));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
        params.setMargins(dp(2),0,dp(2),0);
        b.setLayoutParams(params);
    }
    private boolean matches(JSONObject s){
        if(socialOnly&&!late&&s.optBoolean("isHourlyCourt"))return false;
        boolean pickle=(field(s,"sportCode")+field(s,"sportName")).toLowerCase(Locale.ROOT).contains("pickle");
        return sport==0 || (sport==2)==pickle;
    }
    private String amount(long value){return NumberFormat.getIntegerInstance(new Locale("vi","VN")).format(value)+" đ";}
    private void showAgain(Object data){page.removeAllViews();render(data);}
    void render(Object data){
        String[] sports={"Cả hai môn","Cầu lông","Pickleball"};
        if(!late){
            LinearLayout nav=row();
            choice(nav,"‹ Trước",()->{dayFilter=-1;monday.add(Calendar.DATE,-7);load();});
            choice(nav,"Hôm nay",()->{
                dayFilter=-1;monday.setTimeInMillis(System.currentTimeMillis());
                monday.add(Calendar.DATE,-((monday.get(Calendar.DAY_OF_WEEK)+5)%7));load();
            });
            choice(nav,"Sau ›",()->{dayFilter=-1;monday.add(Calendar.DATE,7);load();});
            line(page,DisplayTime.date(date(0))+" – "+DisplayTime.date(date(6)),R.drawable.ic_nav_sessions);
        }
        LinearLayout filters=row();
        choice(filters,sports[sport]+" ▾",()->new MaterialAlertDialogBuilder(this).setTitle("Môn thể thao")
                .setItems(sports,(d,i)->{sport=i;showAgain(data);}).show());
        if(late){offers((JSONArray)data);return;}
        JSONArray[] result=(JSONArray[])data;
        JSONArray slots=result[0],sessions=result[1];
        String[] labels=new String[slots.length()+1];
        labels[0]="Mọi giờ";
        int selected=0;
        for(int i=0;i<slots.length();i++){
            JSONObject item=slots.optJSONObject(i);
            labels[i+1]=field(item,"label");
            if(labels[i+1].isEmpty())labels[i+1]=DisplayTime.hour(field(item,"startTime"))+" – "+DisplayTime.hour(field(item,"endTime"));
            if(item.optLong("id")==slot)selected=i+1;
        }
        if(selected==0)slot=0;
        choice(filters,labels[selected]+" ▾",()->new MaterialAlertDialogBuilder(this).setTitle("Khung giờ")
                .setItems(labels,(d,i)->{slot=i==0?0:slots.optJSONObject(i-1).optLong("id");showAgain(data);}).show());
        if(guest){
            LinearLayout tools=row();
            choice(tools,dayFilter<0?"Chọn ngày":"Ngày "+DisplayTime.date(date(dayFilter)),()->{
                Calendar initial=(Calendar)monday.clone();
                initial.add(Calendar.DATE,Math.max(dayFilter,0));
                new android.app.DatePickerDialog(this,(picker,y,m,d)->{
                    monday.set(y,m,d);
                    dayFilter=(monday.get(Calendar.DAY_OF_WEEK)+5)%7;
                    monday.add(Calendar.DATE,-dayFilter);
                    grid=false;
                    load();
                },initial.get(Calendar.YEAR),initial.get(Calendar.MONTH),initial.get(Calendar.DATE)).show();
            });
            choice(tools,socialOnly?"Lịch Social ▾":"Tất cả loại ▾",()->new MaterialAlertDialogBuilder(this)
                .setTitle("Loại buổi chơi").setItems(new String[]{"Tất cả","Lịch Social","Vé giờ lẻ"},(d,i)->{
                    if(i==2)startActivity(GuestAccess.to(this,ScheduleActivity.class).putExtra("late",true).putExtra("sport",sport));
                    else{socialOnly=i==1;showAgain(data);}
                }).show());
            LinearLayout rental=row();
            choice(rental,"Đặt sân riêng",()->{
                Intent intent=GuestAccess.to(this,BookingActivity.class).putExtra("pickle",sport==2);
                if(dayFilter>=0&&date(dayFilter).compareTo(today())>=0)intent.putExtra("day",date(dayFilter));
                startActivity(intent);
            });
            choice(rental,"Xóa bộ lọc",()->{dayFilter=-1;socialOnly=false;sport=0;slot=0;showAgain(data);});
        }
        CheckBox only=new CheckBox(this);
        only.setText("Chỉ hiện buổi đủ điều kiện trình độ");only.setChecked(eligible);
        only.setMinHeight(dp(48));if(!guest)page.addView(only);
        only.setOnCheckedChangeListener((v,on)->{eligible=on;showAgain(data);});
        button(page,grid?"Xem danh sách theo ngày":"Xem bảng giờ theo tuần",()->{grid=!grid;dayFilter=-1;showAgain(data);});
        if(grid){timetable(slots,sessions,labels);return;}
        for(int day=0;day<7;day++){
            if(dayFilter>=0&&dayFilter!=day)continue;
            String key=date(day);
            List<JSONObject> items=new ArrayList<>();
            for(int i=0;i<sessions.length();i++){
                JSONObject s=sessions.optJSONObject(i);
                if(s==null||!key.equals(field(s,"sessionDate"))||!matches(s))continue;
                if(slot!=0&&s.optLong("timeSlotId")!=slot)continue;
                if(eligible&&!s.optBoolean("isEligibleSuggestion"))continue;
                items.add(s);
            }
            items.sort(Comparator.comparing(s->field(s,"startTime")));
            LinearLayout box=card();
            line(box,(day==6?"Chủ nhật":"Thứ "+(day+2))+" · "+DisplayTime.date(key),R.drawable.ic_nav_sessions);
            if(items.isEmpty())line(box,"Không có buổi phù hợp",0);
            for(JSONObject s:items){
                String info=field(s,"timeLabel")+" · "+field(s,"sportName")+" · "+field(s,"courtName")
                    +(guest?"\n"+field(s,"venueName"):"")+"\n"+amount(s.optLong("priceVnd"))+" · "+field(s,"band");
                boolean closed=session(s,"startTime")<=System.currentTimeMillis()||s.optInt("availableSlots")<=0
                        ||!Arrays.asList("open","published").contains(norm(s,"status"));
                button(box,info+(closed?" · Đã khóa":" · Còn "+s.optInt("availableSlots")+" chỗ"),
                        ()->open(s.optLong("id")));
            }
        }
    }

    private void timetable(JSONArray slots,JSONArray sessions,String[] labels){
        HorizontalScrollView scroll=new HorizontalScrollView(this);
        LinearLayout table=new LinearLayout(this);
        table.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(table);
        line(page,"Vuốt ngang để xem các ngày trong tuần",0);
        page.addView(scroll,-1,-2);
        Map<Long,String> times=new LinkedHashMap<>();
        for(int i=0;i<slots.length();i++)times.put(slots.optJSONObject(i).optLong("id"),labels[i+1]);
        Map<String,List<JSONObject>> cells=new HashMap<>();
        for(int i=0;i<sessions.length();i++){
            JSONObject s=sessions.optJSONObject(i);
            if(s==null||!matches(s)||eligible&&!s.optBoolean("isEligibleSuggestion"))continue;
            long slotId=s.optLong("timeSlotId");
            if(!times.containsKey(slotId))times.put(slotId,field(s,"timeLabel"));
            String key=slotId+"@"+field(s,"sessionDate");
            cells.computeIfAbsent(key,k->new ArrayList<>()).add(s);
        }
        LinearLayout head=new LinearLayout(this);
        table.addView(head);
        line(head,"Khung giờ",0).setLayoutParams(new LinearLayout.LayoutParams(dp(106),-2));
        for(int d=0;d<7;d++){
            String caption=(d==6?"CN":"Thứ "+(d+2))+" · "+DisplayTime.date(date(d)).substring(0,5);
            TextView label=line(head,caption,0);
            label.setGravity(android.view.Gravity.CENTER);
            label.setLayoutParams(new LinearLayout.LayoutParams(dp(152),-2));
        }
        if(times.isEmpty())line(page,"Không có khung giờ trong tuần này.",0);
        for(Map.Entry<Long,String> time:times.entrySet()){
            if(slot!=0 && time.getKey()!=slot)continue;
            LinearLayout band=new LinearLayout(this);
            table.addView(band);
            line(band,time.getValue(),0).setLayoutParams(new LinearLayout.LayoutParams(dp(106),-2));
            for(int d=0;d<7;d++){
                LinearLayout cell=new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setBackgroundResource(R.drawable.bg_field);
                cell.setPadding(dp(3),dp(3),dp(3),dp(3));
                LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(dp(148),-2);
                params.setMargins(dp(2),dp(2),dp(2),dp(2));
                band.addView(cell,params);
                List<JSONObject> group=cells.get(time.getKey()+"@"+date(d));
                if(group==null){line(cell,"—",0).setGravity(android.view.Gravity.CENTER);continue;}
                for(JSONObject s:group){
                    boolean closed=session(s,"startTime")<=System.currentTimeMillis()||s.optInt("availableSlots")<=0
                            ||!Arrays.asList("open","published").contains(norm(s,"status"));
                    MaterialButton item=button(cell,field(s,"courtName")+" · "+field(s,"sportName")
                            +"\n"+amount(s.optLong("priceVnd"))+"\n"+(closed?"Đã khóa":s.optInt("availableSlots")+" chỗ"),
                            ()->open(s.optLong("id")));
                    if(guest)item.setMaxLines(7);
                    item.setPaddingRelative(dp(4),dp(8),dp(4),dp(8));
                    if(closed)item.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.tk_muted)));
                    if(closed)item.setTextColor(getColor(R.color.tk_surface));
                }
            }
        }
    }

    private void offers(JSONArray items){
        line(page,"Suất tham gia muộn · Cập nhật sau mỗi 15 giây",R.drawable.ic_ticket);
        int shown=0;
        for(int i=0;i<items.length();i++){
            JSONObject o=items.optJSONObject(i);
            if(o==null||!matches(o)||o.optBoolean("isPaused")||!o.optBoolean("isOpen",true))continue;
            long left=time(field(o,"endsAt"))-System.currentTimeMillis();
            if(left<=0||o.optInt("remaining")<=0)continue;
            shown++;
            LinearLayout box=card();
            line(box,field(o,"sportName")+" · "+field(o,"courtName"),R.drawable.ic_court);
            line(box,field(o,"venueName")+" · "+field(o,"band")+"\nCòn "+o.optInt("remaining")+" suất · "
                    +((left+59999)/60000)+" phút\nGiá gốc "+amount(o.optLong("basePriceVnd")),0);
            button(box,"Xem vé · "+amount(o.optLong("priceVnd")),()->open(o.optLong("sessionId")));
        }
        if(shown==0)line(card(),"Chưa có suất tham gia muộn phù hợp.",0);
    }
}
