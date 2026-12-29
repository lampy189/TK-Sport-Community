package com.tksport.app.presentation.home;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.*;
import android.view.View;
import android.widget.*;
import androidx.activity.result.*;
import androidx.activity.result.contract.ActivityResultContracts;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tksport.app.R;
import com.tksport.app.di.AppContainer;
import com.tksport.app.presentation.auth.LoginActivity;
import static com.tksport.app.data.repository.RefereeRepository.*;
import static com.tksport.app.domain.model.DisplayTime.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.Callable;

public class RefereeActivity extends PlayerPage {
    private static final String[] LABEL={"Bàn trọng tài","Ca của tôi","Điểm danh","Đánh giá kỹ năng",
        "Ngoại lệ trình độ","Khiếu nại đánh giá","Vật tư buổi chơi","Thông báo","Người tham gia","Chọn người chơi","Vật tư tại sân","Thông tin kỹ năng","Phiếu đánh giá"};
    private static final int[] ICON={R.drawable.ic_people,R.drawable.ic_nav_sessions,R.drawable.ic_ticket,
        R.drawable.ic_level,R.drawable.ic_tune,R.drawable.ic_chat,R.drawable.ic_nav_shop,R.drawable.ic_nav_notifications};
    private int mode,filter;
    private final Runnable refresh=new Runnable(){
        public void run(){
            if(hasWindowFocus()&&!busy&&(mode==1||mode==3||mode==7||mode==9))load();
            page.postDelayed(this,30000);
        }
    };
    @Override protected void onResume(){super.onResume();page.postDelayed(refresh,30000);}
    @Override protected void onPause(){page.removeCallbacks(refresh);super.onPause();}
    private void soft(com.google.android.material.button.MaterialButton b){
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.tk_primary_container)));
        b.setTextColor(getColor(R.color.tk_on_primary_container));
        b.setIconTint(android.content.res.ColorStateList.valueOf(getColor(R.color.tk_on_primary_container)));
    }
    private long session,player;
    private String day="",week="";
    private JSONObject selected;
    private boolean dirty;
    private static final TimeZone VN=TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
    private static SimpleDateFormat fmt(String pattern){
        SimpleDateFormat f=new SimpleDateFormat(pattern,Locale.ROOT);f.setTimeZone(VN);return f;
    }
    private static String iso(Calendar c){return fmt("yyyy-MM-dd").format(c.getTime());}
    private static String s(JSONObject o,String key){return o==null||o.isNull(key)?"":o.optString(key);}
    private static List<JSONObject> rows(JSONArray a){
        List<JSONObject> out=new ArrayList<>();
        if(a!=null)for(int i=0;i<a.length();i++)if(a.optJSONObject(i)!=null)out.add(a.optJSONObject(i));
        return out;
    }
    private static String info(JSONObject o){
        String sport=s(o,"sportName"),court=s(o,"courtName");
        if(sport.isEmpty())sport=s(o,"name");
        if(court.isEmpty())court=s(o,"court");
        return sport.replace("Badminton","Cầu lông")+" · "+court;
    }
    private static String time(JSONObject o){
        return date(s(o,"sessionDate"))+"   "+hour(s(o,"startTime"))+" – "+hour(s(o,"endTime"));
    }
    private static boolean future(JSONObject o){
        try{return fmt("yyyy-MM-dd HH:mm").parse(s(o,"sessionDate")+" "+hour(s(o,"startTime"))).after(new Date());}
        catch(Exception e){return false;}
    }
    private boolean canScore(){
        if(future(selected))return false;
        String d=s(selected,"scoringDeadline");
        if(d.isEmpty())return true;
        try{return fmt("yyyy-MM-dd'T'HH:mm:ssXXX").parse(d.replaceFirst("[.]\\d+","")).getTime()>=System.currentTimeMillis();}
        catch(Exception e){return false;}
    }
    @Override protected void onCreate(Bundle saved){
        Intent i=getIntent();mode=i.getIntExtra("mode",0);player=i.getLongExtra("player",0);
        try{selected=new JSONObject(i.getStringExtra("session")==null?"{}":i.getStringExtra("session"));}
        catch(JSONException e){throw new IllegalStateException(e);}
        session=selected.optLong("sessionId",selected.optLong("id"));
        if(mode==6)day=iso(Calendar.getInstance(VN));
        if(saved!=null){day=saved.getString("day","");week=saved.getString("week","");filter=saved.getInt("filter");}
        super.onCreate(saved);
        new WorkNotices(this,findViewById(R.id.ticket_toolbar),"Referee",mode==7,mode==7?snapshot->{
            if(!busy&&snapshot.optJSONArray("items")!=null){
                page.removeAllViews();render(snapshot.optJSONArray("items"));
            }
        }:null);
        model.state.observe(this,state->{
            if(state!=null&&state.error!=null){
                notice.setVisibility(View.VISIBLE);
                if(mode==12&&page.getChildCount()==0)findViewById(R.id.ticket_refresh).setVisibility(View.VISIBLE);
                if(mode==12&&model.cache.containsKey("saved"))notice.setText("Đã lưu nháp. "+state.error);
            }
        });
        if(mode==0){
            com.google.android.material.appbar.MaterialToolbar bar=findViewById(R.id.ticket_toolbar);
            bar.setNavigationIcon(null);
            findViewById(R.id.ticket_refresh).setVisibility(View.GONE);
            bar.getMenu().add("Tải lại").setIcon(R.drawable.ic_refresh).setShowAsActionFlags(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
                .setOnMenuItemClickListener(item->{if(!busy)load();return true;});
            bar.getMenu().add("Đăng xuất").setOnMenuItemClickListener(item->{logout();return true;});
        }
        if(mode==12){
            findViewById(R.id.ticket_refresh).setVisibility(View.GONE);
            ((com.google.android.material.appbar.MaterialToolbar)findViewById(R.id.ticket_toolbar))
                .setNavigationOnClickListener(v->leave());
            getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){
                public void handleOnBackPressed(){leave();}
            });
        }
    }
    private void leave(){
        if(busy)return;
        if(!dirty){finish();return;}
        new MaterialAlertDialogBuilder(this).setMessage("Bỏ thay đổi chưa lưu?")
            .setNegativeButton("Ở lại",null).setPositiveButton("Bỏ thay đổi",(d,w)->finish()).show();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putString("day",day);out.putString("week",week);out.putInt("filter",filter);super.onSaveInstanceState(out);
    }
    private final ActivityResultLauncher<Intent> child=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),r->{
        if(!busy&&mode!=12)load();
    });
    private void open(int target,JSONObject row,long id){
        child.launch(new Intent(this,RefereeActivity.class).putExtra("mode",target)
            .putExtra("session",row.toString()).putExtra("player",id));
    }
    private void logout(){
        new MaterialAlertDialogBuilder(this).setMessage("Đăng xuất tài khoản trọng tài?")
            .setNegativeButton("Ở lại",null).setPositiveButton("Đăng xuất",(d,w)->model.run("exit",()->{
                SportMessagingService.signOut(getApplicationContext());
                try{AppContainer.REPOSITORY.logout();}catch(Exception ignored){}
                return "exit";
            })).show();
    }
    @Override String title(){return LABEL[mode];}
    @Override boolean retainOnError(){return true;}
    private String person(){return SKILL+"sessions/"+session+"/players/"+player;}
    @Override Object fetch()throws Exception{
        switch(mode){
            case 0:{
                JSONObject me=account();
                long center=me.optLong("selectedVenueId",me.optLong("venueId"));
                if(center>0){
                    me.put("center","Cơ sở #"+center);
                    try{
                        for(com.tksport.app.domain.model.ApiModels.Center c:AppContainer.REPOSITORY.centers())
                            if(c.id==center)me.put("center",c.name);
                    }catch(com.tksport.app.domain.repository.ApiException e){if(e.status==401)throw e;}
                    catch(java.io.IOException ignored){}
                }
                return me;
            }
            case 1:return body("me",account().getLong("id"),"rows",list("/api/shifts/mine"));
            case 2:return list(ASSIGNED);
            case 3:return list(SKILL+"sessions");
            case 4:case 5:return list(REVIEWS+(mode==4?"exceptions":"appeals"));
            case 6:return list(STOCK+(day.isEmpty()?"":"?date="+day));
            case 7:return read("/api/notifications").getJSONArray("items");
            case 8:return list(ASSIGNED+"/"+session+"/attendees");
            case 9:return list(SKILL+"sessions/"+session+"/attendees");
            case 10:return body("detail",read(STOCK+"/"+session),"products",list(STOCK+"/products"));
            case 11:return read(person()+"/context");
            case 12:return send(person()+"/assessment",body());
            default:throw new IllegalArgumentException();
        }
    }
    @Override void render(Object data){
        notice.setVisibility(View.GONE);
        if("exit".equals(data)){
            startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK|Intent.FLAG_ACTIVITY_NEW_TASK));return;
        }
        JSONObject o=data instanceof JSONObject?(JSONObject)data:null;
        JSONArray a=data instanceof JSONArray?(JSONArray)data:null;
        switch(mode){
            case 0:{
                if(getIntent().getBooleanExtra("push",false)){
                    getIntent().removeExtra("push");open(7,body(),0);
                }
                LinearLayout hello=card();
                line(hello,"Chào "+s(o,"fullName"),R.drawable.ic_people);
                line(hello,s(o,"email"),0);
                if(!o.isNull("center"))line(hello,s(o,"center"),R.drawable.ic_pin);
                LinearLayout row=null;
                for(int i=1;i<=7;i++){
                    int target=i;
                    if(i%2==0){row=new LinearLayout(this);page.addView(row,-1,-2);}
                    LinearLayout box=i==1?hello:row;
                    com.google.android.material.button.MaterialButton b=button(box,LABEL[i],()->open(target,body(),0));
                    b.setIconResource(ICON[i]);
                    if(i>1){
                        soft(b);b.setIconGravity(com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_TOP);
                        b.setPadding(dp(4),dp(8),dp(4),dp(8));
                        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(96),1);
                        lp.setMargins(dp(3),0,dp(3),0);b.setLayoutParams(lp);
                    }
                }
                break;
            }
            case 1:sessions(o.optJSONArray("rows"),o.optLong("me"));break;
            case 2:case 3:sessions(a,0);break;
            case 4:case 5:reviews(a);break;
            case 6:pickDate();for(JSONObject row:rows(a)){
                LinearLayout box=card();line(box,info(row),ICON[6]);line(box,s(row,"timeLabel"),0);
                button(box,"Xem vật tư",()->open(10,row,0));
            }break;
            case 7:notifications(a);break;
            case 8:if(o!=null)ticket(o);else roster(a);break;
            case 9:players(a);break;
            case 10:supplies(o.optJSONObject("detail"),o.optJSONArray("products"));break;
            case 11:context(o);break;
            case 12:assessment(o);
                if("assessment".equals(model.state.getValue().action))notice.setText("published".equalsIgnoreCase(s(o,"status"))?"Đã công bố.":"Đã lưu nháp.");
                break;
        }
        if(a!=null&&a.length()==0&&mode>=6)line(page,"Chưa có dữ liệu.",0);
    }
    private EditText field(LinearLayout box,String hint,int max,boolean numeric){
        EditText e=new EditText(this);e.setHint(hint);e.setMinHeight(dp(48));
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        if(numeric)e.setInputType(InputType.TYPE_CLASS_NUMBER);
        box.addView(e,-1,-2);return e;
    }
    private void pickDate(){
        LinearLayout group=card();
        button(group,day.isEmpty()?"Chọn ngày":date(day),()->{
            Calendar c=Calendar.getInstance(VN);
            try{if(!day.isEmpty())c.setTime(fmt("yyyy-MM-dd").parse(day));}catch(Exception ignored){}
            new DatePickerDialog(this,(v,y,m,d)->{c.set(y,m,d);day=iso(c);week="";load();},
                c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH)).show();
        });
        if(mode==6)return;
        LinearLayout nav=new LinearLayout(this);group.addView(nav);
        for(int offset=-1;offset<=1;offset++){
            int step=offset;
            com.google.android.material.button.MaterialButton move=button(nav,step==0?"Tuần này":step<0?"‹ Trước":"Sau ›",()->{
                Calendar c=Calendar.getInstance(VN);
                try{if(step!=0&&!week.isEmpty())c.setTime(fmt("yyyy-MM-dd").parse(week));}catch(Exception ignored){}
                c.add(Calendar.DATE,step*7-(c.get(Calendar.DAY_OF_WEEK)+5)%7);week=iso(c);day="";load();
            });
            soft(move);move.setPadding(dp(2),0,dp(2),0);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(52),1);lp.setMargins(dp(2),0,dp(2),0);move.setLayoutParams(lp);
        }
        if(!week.isEmpty())line(group,"Tuần từ "+date(week),0);
        if(!day.isEmpty()||!week.isEmpty())button(group,"Mọi ngày",()->{week=day="";load();});
        if(mode==1){
            String[] labels={"Tất cả ca","Sắp tới","Chưa nhận"};
            button(group,labels[filter]+" ▾",()->new MaterialAlertDialogBuilder(this).setItems(labels,(d,i)->{filter=i;load();}).show());
        }
    }
    private void sessions(JSONArray a,long me){
        pickDate();
        List<JSONObject> items=rows(a);
        items.sort(Comparator.comparing(row->s(row,"sessionDate")+s(row,"startTime")));
        int count=0;
        Map<String,LinearLayout> days=new HashMap<>();
        if(!week.isEmpty()){
            HorizontalScrollView scroll=new HorizontalScrollView(this);
            LinearLayout timeline=new LinearLayout(this);scroll.addView(timeline);page.addView(scroll,-1,-2);
            Calendar c=Calendar.getInstance(VN);
            try{c.setTime(fmt("yyyy-MM-dd").parse(week));}catch(Exception ignored){}
            for(int j=0;j<7;j++){
                LinearLayout column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);
                column.setPadding(dp(3),0,dp(3),0);timeline.addView(column,dp(142),-2);
                String key=iso(c);days.put(key,column);
                line(column,(j==6?"CN":"Thứ "+(j+2))+" · "+date(key).substring(0,5),0);
                c.add(Calendar.DATE,1);
            }
        }
        Calendar end=Calendar.getInstance(VN);
        try{if(!week.isEmpty()){end.setTime(fmt("yyyy-MM-dd").parse(week));end.add(Calendar.DATE,7);}}catch(Exception ignored){}
        for(JSONObject row:items){
            String date=s(row,"sessionDate");
            if(!day.isEmpty()&&!day.equals(date))continue;
            if(!week.isEmpty()&&(date.compareTo(week)<0||date.compareTo(iso(end))>=0))continue;
            JSONObject mine=null;
            for(JSONObject ref:rows(row.optJSONArray("referees")))if(ref.optLong("id")==me)mine=ref;
            boolean accepted=mine!=null&&mine.optBoolean("accepted");
            boolean active=future(row)&&!s(row,"status").toLowerCase(Locale.ROOT).matches("cancelled|canceled|completed|ended");
            if(mode==1&&filter>0&&(!active||filter==2&&accepted))continue;
            count++;
            if(days.containsKey(date)){
                String label=hour(s(row,"startTime"))+" – "+hour(s(row,"endTime"))+"\n"+info(row);
                if(mode==1)label+="\n"+(accepted?"Đã nhận":"Chưa nhận");
                Button cell=button(days.get(date),label,()->{
                    if(mode==1){day=date;week="";load();}
                    else open(mode==2?8:9,row,0);
                });
                cell.setPadding(dp(3),dp(4),dp(3),dp(4));
                cell.setEnabled(mode!=2||!row.optBoolean("wholeCourt"));
            }
            LinearLayout box=card();line(box,info(row),ICON[mode]);line(box,time(row),0);
            if(mode==1){
                line(box,accepted?"Đã nhận ca":active?"Chưa nhận ca":"Đã đóng nhận ca",0);
                if(active&&!accepted&&mine!=null)button(box,"Nhận ca",()->confirm("Nhận ca "+info(row)+" · "+time(row)+"?",
                    ()->change("/api/shifts/"+row.optLong("id")+"/accept",body())));
            }else if(mode==2){
                line(box,s(row,"venueName")+"\n"+s(row,"conditionMessage"),0);
                button(box,"Mở điểm danh",()->open(8,row,0)).setEnabled(!row.optBoolean("wholeCourt"));
            }else button(box,"Danh sách người chơi",()->open(9,row,0));
        }
        if(count==0)line(page,"Không có ca phù hợp.",0);
    }

    private final ActivityResultLauncher<Intent> scan=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),r->{
        if(r.getResultCode()==RESULT_OK&&r.getData()!=null)inspect(r.getData().getStringExtra("code"));
    });
    private final ActivityResultLauncher<String> image=registerForActivityResult(new ActivityResultContracts.GetContent(),uri->{
        if(uri!=null)model.run("inspect",()->inspectCode(RefereeScanActivity.decode(getContentResolver(),uri)));
    });
    private JSONObject inspectCode(String code)throws Exception{
        if(code==null||code.trim().isEmpty()||code.length()>100)throw new IllegalArgumentException("Mã vé không hợp lệ.");
        return send(CHECK+"inspect",body("sessionId",session,"ticketCode",code.trim()));
    }
    private void inspect(String code){model.run("inspect",()->inspectCode(code));}
    private void roster(JSONArray a){
        LinearLayout box=card();line(box,info(selected),ICON[2]);line(box,time(selected)+"\n"+s(selected,"conditionMessage"),0);
        button(box,"Quét mã QR",()->scan.launch(new Intent(this,RefereeScanActivity.class)));
        button(box,"Chọn ảnh QR",()->image.launch("image/*"));
        EditText code=field(box,"Mã vé",100,false);
        button(box,"Kiểm tra vé",()->inspect(code.getText().toString()));
        int n=0;
        for(JSONObject p:rows(a))if(p.optBoolean("checkedIn"))n++;
        line(page,"Đã điểm danh "+n+"/"+a.length(),R.drawable.ic_people);
        for(JSONObject p:rows(a)){
            LinearLayout b=card();line(b,s(p,"fullName")+(p.optBoolean("groupGuest")?" · Khách nhóm":""),R.drawable.ic_player_avatar);
            line(b,(p.optBoolean("checkedIn")?"Đã vào sân":"Chưa vào sân")+" · "+s(p,"currentBand")+(p.optBoolean("isProvisional")?" · Tạm xếp hạng":""),0);
        }
    }
    private void ticket(JSONObject o){
        JSONObject game=o.isNull("courtName")?selected:o;
        LinearLayout box=card();line(box,info(game),ICON[2]);line(box,time(game)+"\nMã vé "+s(o,"ticketCode"),0);
        if(!o.isNull("remainingAdmissions"))line(box,"Còn "+o.optInt("remainingAdmissions")+" lượt vào sân",0);
        List<JSONObject> seats=rows(o.optJSONArray("groupSeats"));
        if(seats.size()<2||o.optBoolean("checkedIn"))seats=Collections.singletonList(o);
        for(JSONObject seat:seats){
            LinearLayout b=card();
            String name=s(seat,"holderName");line(b,name,R.drawable.ic_people);
            if(seat.optBoolean("checkedIn")){
                line(b,"Đã điểm danh",0);
                if(o.optInt("remainingAdmissions")>0)button(b,"Kiểm tra lượt tiếp theo",()->inspect(s(o,"ticketCode")));
                continue;
            }
            CheckBox verified=new CheckBox(this);verified.setText("Đã đối chiếu đúng người và đúng sân");b.addView(verified);
            Button submit=button(b,"Xác nhận điểm danh",()->model.run("admit",()->send(CHECK+"confirm",
                body("sessionId",session,"ticketCode",seat.optString("ticketCode",s(o,"ticketCode")),"expectedTicketId",seat.getLong("ticketId")))));
            submit.setEnabled(false);verified.setOnCheckedChangeListener((v,on)->submit.setEnabled(on));
        }
        button(page,"Quay lại danh sách",this::load);
    }
    private void players(JSONArray a){
        line(page,info(selected),ICON[3]);line(page,time(selected),0);
        if(!canScore())line(page,future(selected)?"Buổi chơi chưa bắt đầu.":"Đã hết hạn chấm điểm.",0);
        String[] palette={"đỏ","cam","vàng","xanh lá","xanh ngọc","xanh dương","tím","hồng"};
        int[] colors={0xffd32f2f,0xfff57c00,0xffefbd00,0xff388e3c,0xff008e9b,0xff2163d5,0xff8043bd,0xffd43e87};
        int seed=(int)session;
        for(int i=7;i>0;i--){
            seed=seed*1664525+1013904223;
            int j=(int)(((seed&0xffffffffL)*(i+1))>>>32);
            String tmp=palette[i];palette[i]=palette[j];palette[j]=tmp;
            int swap=colors[i];colors[i]=colors[j];colors[j]=swap;
        }
        List<JSONObject> list=rows(a);list.sort(Comparator.comparingLong(p->p.optLong("playerId")));
        int i=0;
        for(JSONObject p:list){
            long id=p.optLong("playerId");
            LinearLayout b=card();line(b,s(p,"name")+" · "+s(p,"band"),R.drawable.ic_player_avatar);
            TextView band=line(b,"  Băng tay "+palette[i%8],0);
            android.graphics.drawable.GradientDrawable dot=new android.graphics.drawable.GradientDrawable();
            dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);dot.setColor(colors[i++%8]);dot.setBounds(0,0,dp(20),dp(20));
            band.setCompoundDrawables(dot,null,null,null);
            button(b,"Thông tin kỹ năng",()->open(11,selected,id));
            boolean exists=!p.isNull("assessmentId");
            if(p.isNull("profileId"))line(b,"Thiếu hồ sơ môn",0);
            else button(b,exists?"Xem phiếu":"Chấm điểm",()->{
                Intent form=new Intent(this,RefereeActivity.class).putExtra("mode",12).putExtra("player",id)
                    .putExtra("name",s(p,"name")).putExtra("session",selected.toString());
                child.launch(form);
            }).setEnabled(exists||canScore());
        }
    }
    private static String score(JSONObject o,String key){
        if(o==null||o.isNull(key))return "—";
        return Math.max(1,Math.min(10,o.optInt(key)/10+1))+"/10";
    }
    private void history(LinearLayout b,JSONArray a){
        for(JSONObject h:rows(a))line(b,date(s(h,"sessionDate"))+" · "+score(h,"oldScore")+" "+s(h,"oldBand")+" → "+score(h,"newScore")+" "+s(h,"newBand"),0);
    }
    private void context(JSONObject o){
        JSONObject p=o.optJSONObject("profile");
        LinearLayout b=card();line(b,s(o,"name"),ICON[3]);
        line(b,s(p,"sport")+" · "+score(p,"currentScore")+" "+s(p,"currentBand")+" · "+("rated".equalsIgnoreCase(s(p,"ratingStatus"))?"Đã đánh giá":"Tạm xếp hạng"),0);
        line(b,"Lịch sử kết quả",ICON[3]);history(b,o.optJSONArray("ratings"));
        line(b,"Buổi đã tham gia",ICON[1]);
        for(JSONObject row:rows(o.optJSONArray("participation")))line(b,date(s(row,"sessionDate"))+" · "+hour(s(row,"startTime"))+" · "+s(row,"court"),0);
    }
    private void assessment(JSONObject form){
        notice.setVisibility(View.VISIBLE);
        findViewById(R.id.ticket_refresh).setVisibility(View.GONE);
        dirty=false;
        LinearLayout b=card();line(b,getIntent().getStringExtra("name")+" · #"+player,ICON[3]);line(b,info(selected),0);
        line(b,"Hiện tại "+score(form,"currentScore")+" "+s(form,"currentBand"),0);
        if("published".equalsIgnoreCase(s(form,"status"))||!canScore()){
            line(b,("published".equalsIgnoreCase(s(form,"status"))?"Đã công bố":"Chỉ xem")+" · "+score(form,"totalScore")+"\n"+s(form,"comment"),0);return;
        }
        String[] scale={"Chọn điểm","1 · Yếu","2 · Yếu","3 · Trung bình","4 · Trung bình","5 · Trung bình khá","6 · Trung bình khá","7 · Khá","8 · Khá","9 · Tốt","10 · Tốt"};
        Spinner rating=new Spinner(this);
        rating.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,scale));b.addView(rating,-1,dp(54));
        int original=form.isNull("totalScore")?0:Math.max(1,Math.min(10,form.optInt("totalScore")/10+1));
        rating.setSelection((int)model.cache.getOrDefault("rating",original));
        EditText comment=field(b,"Nhận xét dành cho người chơi",1000,false);
        comment.setText((String)model.cache.getOrDefault("comment",s(form,"comment")));
        Runnable track=()->{
            int n=rating.getSelectedItemPosition();String value=comment.getText().toString();
            dirty=n!=original||!value.equals(s(form,"comment"));
            model.cache.put("rating",n);model.cache.put("comment",value);
        };
        rating.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> v,View view,int i,long id){track.run();}
            public void onNothingSelected(AdapterView<?> v){}
        });
        comment.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence c,int i,int n,int a){}
            public void onTextChanged(CharSequence c,int i,int n,int a){track.run();}
            public void afterTextChanged(Editable e){}
        });
        for(boolean publish:new boolean[]{false,true})button(b,publish?"Công bố kết quả":"Lưu nháp",()->{
            int n=rating.getSelectedItemPosition();String value=comment.getText().toString();
            if(n<1){notice.setText("Chọn điểm từ 1 đến 10.");return;}
            if(!canScore()){notice.setText("Đã hết thời gian chấm điểm.");return;}
            boolean modified=n!=original||!value.equals(s(form,"comment"));
            Runnable apply=()->model.run("assessment",()->{
                JSONObject base=(JSONObject)model.cache.getOrDefault("saved",form);
                JSONObject saved=modified||base!=form?save(base,n,value):form;
                if(modified)model.cache.put("saved",saved);
                JSONObject result=publish?publish(saved,form):saved;
                model.cache.clear();
                return result;
            });
            if(publish)new MaterialAlertDialogBuilder(this).setMessage("Công bố "+n+"/10 cho "+getIntent().getStringExtra("name")+" #"+player+"?")
                .setNegativeButton("Hủy",null).setPositiveButton("Công bố",(d,w)->apply.run()).show();
            else apply.run();
        });
    }

    private String status(String value){
        switch(value){
            case "Pending":return "Chờ xử lý";
            case "Approved":return "Đã duyệt";
            case "Rejected":return "Đã từ chối";
            case "UnderReview":return "Đang xem xét";
            case "Corrected":return "Đã điều chỉnh";
            case "Issued":return "Đã cấp";
            case "Cancelled":return "Đã hủy";
            case "Kept":return "Giữ nguyên";
            default:return value;
        }
    }
    private void reviews(JSONArray a){
        button(page,filter==0?"Chỉ xem đơn đang xử lý":"Xem tất cả",()->{filter=1-filter;load();});
        int count=0;
        for(JSONObject row:rows(a)){
            String state=s(row,"status");
            boolean pending="Pending".equals(state)||mode==5&&"UnderReview".equals(state);
            if(filter==1&&!pending)continue;
            count++;
            LinearLayout b=card();line(b,"#"+s(row,"id")+" · "+s(row,"player")+" · "+s(row,"sport"),ICON[mode]);
            line(b,status(state),0);
            line(b,(mode==4?"Buổi #"+s(row,"sessionId")+" · "+date(s(row,"sessionDate"))+" · Gợi ý "+s(row,"sessionBand"):
                "Kết quả bị khiếu nại "+score(row,"disputedScore")+" "+s(row,"disputedBand"))+
                "\nHiện tại "+(mode==5?score(row,"currentScore")+" ":"")+s(row,"currentBand")+"\n"+s(row,"reason"),0);
            for(JSONObject e:rows(row.optJSONArray("events")))line(b,s(e,"at")+" · "+status(s(e,"status"))+"\n"+s(e,"reason"),0);
            history(b,row.optJSONArray("history"));
            if(!pending)continue;
            EditText reason=field(b,mode==4?"Lý do quyết định":"Nhận xét nội bộ",2000,false);
            for(String action:mode==4?new String[]{"Duyệt","Từ chối"}:new String[]{"Gửi nhận xét nội bộ"}){
                button(b,action,()->{
                    String value=reason.getText().toString().trim();
                    if(value.isEmpty()){reason.setError("Vui lòng nhập nội dung.");return;}
                    String path=mode==4?"exceptions/"+s(row,"id")+"/decision":"appeals/"+s(row,"id")+"/review";
                    confirm(action+" · "+s(row,"player")+"?",()->change(REVIEWS+path,mode==4?
                        body("reason",value,"approved",action.equals("Duyệt")):body("reason",value)));
                });
            }
        }
        if(count==0)line(page,"Chưa có yêu cầu.",0);
    }
    private void notifications(JSONArray a){
        for(JSONObject row:rows(a)){
            LinearLayout b=card();line(b,s(row,"title"),ICON[7]);line(b,s(row,"description"),0);
            if("unread".equals(s(row,"status")))button(b,"Đánh dấu đã đọc",()->model.run("change",()->{
                AppContainer.REPOSITORY.markRead(row.getLong("id"));return true;
            }));
            String type=s(row,"referenceType");
            int target="referee_shift_assigned".equals(type)?1:"referee_skill_exception".equals(type)?4:"referee_rating_appeal".equals(type)?5:0;
            if(target!=0)button(b,LABEL[target],()->{
                if("unread".equals(s(row,"status")))model.run("change",()->{
                    AppContainer.REPOSITORY.markRead(row.getLong("id"));return true;
                });
                open(target,body(),0);
            });
        }
    }
    private int quantity(EditText e,int fallback){
        String raw=e.getText().toString().trim();
        if(raw.isEmpty())return fallback;
        try{return Integer.parseInt(raw);}catch(NumberFormatException invalid){return -1;}
    }
    private void supplies(JSONObject o,JSONArray products){
        String path=STOCK+"/"+session;
        JSONObject item=o.optJSONObject("session");
        line(page,info(item)+" · "+s(item,"timeLabel"),ICON[6]);
        for(JSONObject a:rows(o.optJSONArray("allocations"))){
            LinearLayout b=card();line(b,s(a,"name")+" · "+s(a,"sku"),ICON[6]);
            line(b,"Đã cấp "+s(a,"issued")+" "+s(a,"baseUnit")+" · "+s(a,"recipientName"),0);
            if(a.optBoolean("isReconciled")){
                line(b,"Đã chốt · Dùng "+s(a,"used")+" · Đã trả "+s(a,"returned"),0);continue;
            }
            line(b,"Còn lại "+s(a,"outstanding")+" "+s(a,"baseUnit"),0);
            EditText used=field(b,"Số lượng đã dùng",9,true),returned=field(b,"Số lượng trả lại",9,true);
            used.setText(s(a,"reportedUsed"));returned.setText(s(a,"returnOffered"));
            button(b,"Báo dùng và trả lại",()->{
                int x=quantity(used,-1),y=quantity(returned,0);
                if(x<0||y<0||x+y>a.optInt("outstanding")){used.setError("Kiểm tra số đã dùng và số trả lại.");return;}
                confirm("Báo dùng "+x+", trả "+y+" "+s(a,"baseUnit")+"? Mang phần trả lại đến quầy để xác nhận.",
                    ()->change(path+"/products/"+s(a,"productId")+"/usage",body("usedQuantity",x,"returnQuantity",y)));
            });
        }
        for(JSONObject req:rows(o.optJSONArray("requests"))){
            LinearLayout b=card();line(b,s(req,"name")+" · "+status(s(req,"status")),ICON[6]);
            line(b,req.optString("enteredQuantity",s(req,"quantity"))+" "+req.optString("enteredUnit",s(req,"baseUnit"))+" · "+s(req,"note")+"\n"+s(req,"decisionNote"),0);
            if(!req.isNull("issuedQuantity"))line(b,"Đã cấp "+s(req,"issuedQuantity")+" "+s(req,"baseUnit"),0);
            if("Pending".equals(s(req,"status")))button(b,"Hủy yêu cầu",()->confirm("Hủy yêu cầu "+s(req,"name")+"?",
                ()->change(path+"/requests/"+s(req,"id")+"/cancel",body())));
        }
        if("Cancelled".equals(s(item,"status")))return;
        LinearLayout b=card();line(b,"Yêu cầu vật tư",ICON[6]);
        List<JSONObject> options=rows(products);
        if(options.isEmpty()){line(b,"Chưa có vật tư.",0);return;}
        String[] labels=new String[options.size()];
        for(int i=0;i<labels.length;i++){
            JSONObject p=options.get(i);labels[i]=s(p,"name")+" · Còn "+s(p,"availableQuantity")+" "+s(p,"baseUnit");
        }
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);
        button(b,"Chọn vật tư",()->new MaterialAlertDialogBuilder(this).setItems(labels,(d,i)->{
            form.removeAllViews();JSONObject p=options.get(i);line(form,labels[i],0);
            List<String> units=new ArrayList<>(),titles=new ArrayList<>();
            units.add(s(p,"baseUnit"));titles.add(s(p,"baseUnit"));
            for(JSONObject u:rows(p.optJSONArray("units")))if(u.optInt("factorToBase")>1){
                units.add(s(u,"unitName"));titles.add(s(u,"unitName")+" = "+s(u,"factorToBase")+" "+s(p,"baseUnit"));
            }
            Spinner spin=new Spinner(this);spin.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,titles));form.addView(spin,-1,dp(52));
            EditText count=field(form,"Số lượng",6,true),note=field(form,"Ghi chú",300,false);
            button(form,"Gửi yêu cầu",()->{
                int n=quantity(count,0);String unit=units.get(spin.getSelectedItemPosition()),memo=note.getText().toString().trim();
                if(n<1||n>100000){count.setError("Nhập từ 1 đến 100.000.");return;}
                confirm("Yêu cầu "+n+" "+unit+" · "+s(p,"name")+"?",()->change(path+"/requests",
                    body("productId",p.getLong("id"),"quantity",n,"unitName",unit.equals(s(p,"baseUnit"))?null:unit,"note",memo.isEmpty()?null:memo)));
            });
        }).show());
        b.addView(form,-1,-2);
    }
}
