package com.tksport.app.presentation.home;
import com.tksport.app.domain.model.DisplayTime;

import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tksport.app.R;
import com.tksport.app.presentation.common.PanelStyle;
import com.tksport.app.di.AppContainer;
import com.tksport.app.data.repository.*;
import com.tksport.app.presentation.common.*;
import com.tksport.app.presentation.auth.LoginActivity;
import org.json.*;
import java.util.*;
import java.text.*;
import java.util.concurrent.Callable;
import static com.tksport.app.domain.model.TicketRules.*;

public final class CommunityActivity extends AppCompatActivity {
    private final CommunityRepository repo=new CommunityRepository(AppContainer.API);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final String[] modes={"members","suggestions","friends","requests","invitations","sent"};
    private final String[] labels={"Tìm người chơi","Gợi ý kết bạn","Bạn bè và tin nhắn","Yêu cầu kết bạn","Lời mời chơi đã nhận","Lời mời chơi đã gửi"};
    private RequestViewModel model;
    private LinearLayout page;
    private TextView notice;
    private EditText input;
    private MaterialButton submit;
    private Spinner picker;
    private ScrollView scroll;
    private String mode,name,query="";
    private long id;
    private boolean busy,active,started;
    private String shown="";
    private int sportFilter,levelFilter;
    private final String[] sports={"Mọi môn","Cầu lông","Pickleball"};
    private final String[] levels={"Mọi trình độ","1–2 · Yếu","3–4 · Trung bình","5–6 · Trung bình khá","7–8 · Khá","9–10 · Tốt"};
    private MaterialButton tools;
    private final Runnable poll=()->{if(active&&!busy)load();};

    public static Intent intent(Context context,String mode,long id,String name){
        return new Intent(context,CommunityActivity.class).putExtra("mode",mode).putExtra("id",id).putExtra("name",name);
    }

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        setContentView(R.layout.activity_community);
        EdgeInsets.apply(this,R.id.community_root);
        mode=getIntent().getStringExtra("mode");
        id=getIntent().getLongExtra("id",0);
        name=getIntent().getStringExtra("name");
        if(saved!=null){mode=saved.getString("mode",mode);query=saved.getString("query","");}
        MaterialToolbar bar=findViewById(R.id.community_bar);
        bar.setNavigationOnClickListener(v->finish());
        bar.setTitle("chat".equals(mode)?name:"candidates".equals(mode)||"eligible".equals(mode)?"Mời chơi · "+name:getString(R.string.community));
        page=findViewById(R.id.community_content);
        scroll=findViewById(R.id.community_scroll);
        input=findViewById(R.id.community_input);
        submit=findViewById(R.id.community_submit);
        picker=findViewById(R.id.community_mode);
        notice=findViewById(R.id.community_notice);
        model=new ViewModelProvider(this,new RequestViewModel.Factory(AppContainer.REPOSITORY,AppContainer.IO)).get(RequestViewModel.class);
        int index=Arrays.asList(modes).indexOf(mode);
        if(index<0)picker.setVisibility(View.GONE);
        else{
            picker.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));
            picker.setSelection(index);
            picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
                public void onNothingSelected(AdapterView<?> p){}
                public void onItemSelected(AdapterView<?> p,View v,int pos,long key){
                    if(mode.equals(modes[pos]))return;
                    mode=modes[pos];page.removeAllViews();scroll.scrollTo(0,0);controls();load();
                }
            });
        }
        if(saved!=null){sportFilter=saved.getInt("sport");levelFilter=saved.getInt("level");}
        tools=new MaterialButton(this);
        LinearLayout root=findViewById(R.id.community_root);
        root.addView(tools,root.indexOfChild(picker)+1,new LinearLayout.LayoutParams(-1,-2));
        tools.setOnClickListener(v->{
            if("chat".equals(mode))startActivity(intent(this,"eligible",id,name).putExtra("share",true));
            else filters();
        });
        controls();
        submit.setOnClickListener(v->{
            if(busy)return;
            String value=input.getText().toString().trim();
            if("chat".equals(mode)){
                if(value.isEmpty()){input.setError(getString(R.string.message_hint));return;}
                model.run("send",()->repo.send(id,value));
            }else{
                if("members".equals(mode))query=value;
                load();
            }
        });
        model.state.observe(this,this::receive);
        if(model.state.getValue()==null)load();
    }

    private void controls(){
        boolean chat="chat".equals(mode),search="members".equals(mode);
        tools.setVisibility(chat||search?View.VISIBLE:View.GONE);
        tools.setIconResource(chat?R.drawable.ic_nav_sessions:R.drawable.ic_tune);
        tools.setText(chat?"Mời chơi trong chat":sports[sportFilter]+" · "+levels[levelFilter]);
        input.setVisibility(chat||search?View.VISIBLE:View.GONE);
        input.setHint(chat?R.string.message_hint:R.string.member_search);
        ((MaterialButton)submit).setIconResource(chat?R.drawable.ic_send:search?R.drawable.ic_search:R.drawable.ic_refresh);
        submit.setText(chat?R.string.skill_send:search?R.string.community_search:R.string.api_refresh);
    }

    private void load(){
        if(busy)return;
        String target=mode,keywords=query;
        model.run("list",()->{
            switch(target){
                case "members":return repo.members(keywords);
                case "suggestions":return repo.suggestions();
                case "friends":return repo.friends();
                case "requests":return repo.requests();
                case "chat":return repo.messages(id);
                case "candidates":return repo.candidates(id);
                case "eligible":return repo.eligible(id);
                default:return repo.invitations();
            }
        });
    }

    private void schedule(){
        handler.removeCallbacks(poll);
        if(active&&("chat".equals(mode)||"friends".equals(mode)))handler.postDelayed(poll,"chat".equals(mode)?5000:15000);
    }
    @Override protected void onResume(){
        super.onResume();active=true;
        if(started)load();
        started=true;schedule();
    }
    @Override protected void onPause(){active=false;handler.removeCallbacks(poll);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle state){
        state.putInt("sport",sportFilter);state.putInt("level",levelFilter);
        state.putString("mode",mode);state.putString("query",query);super.onSaveInstanceState(state);
    }

    private void receive(RequestViewModel.State s){
        if(s==null)return;
        busy=s.busy;
        submit.setEnabled(!busy);
        picker.setEnabled(!busy);
        input.setEnabled(!busy||!"send".equals(s.action));
        findViewById(R.id.community_progress).setVisibility(busy?View.VISIBLE:View.INVISIBLE);
        if(busy)return;
        if(s.unauthorized){
            startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();return;
        }
        if(s.error!=null){
            notice.setText("send".equals(s.action)?getString(R.string.chat_error):s.error);
            schedule();return;
        }
        notice.setText("");
        if("read".equals(s.action)){model.consume();schedule();return;}
        if(!"list".equals(s.action)){
            if("send".equals(s.action)){input.setText("");shown="";}
            if("invite".equals(s.action))Toast.makeText(this,Boolean.TRUE.equals(s.value)?R.string.sent_invite:R.string.invite_exists,Toast.LENGTH_SHORT).show();
            if("invite".equals(s.action)&&getIntent().getBooleanExtra("share",false)){finish();return;}
            if("add".equals(s.action))Toast.makeText(this,"Đã gửi lời mời kết bạn.",Toast.LENGTH_SHORT).show();
            if("remove".equals(s.action))Toast.makeText(this,"Đã hủy kết bạn.",Toast.LENGTH_SHORT).show();
            if("accept".equals(s.action))Toast.makeText(this,"Đã nhận lời. Kiểm tra người thanh toán và hạn giữ chỗ.",Toast.LENGTH_LONG).show();
            model.consume();load();return;
        }
        if("chat".equals(mode)){chat((JSONArray)s.value);schedule();return;}
        page.removeAllViews();
        if(s.value instanceof JSONObject)invitations((JSONObject)s.value);
        else{
            JSONArray data=(JSONArray)s.value;
            for(int i=0;i<data.length();i++){
                JSONObject row=data.optJSONObject(i);
                if(row==null)continue;
                if("candidates".equals(mode)||"eligible".equals(mode))candidate(row);
                else if(!"members".equals(mode)||matches(row))member(row);
            }
        }
        if(page.getChildCount()==0)line(page,getString(R.string.community_empty),false);
        schedule();
    }

    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private LinearLayout card(){
        MaterialCardView card=new MaterialCardView(this);
        var params=new LinearLayout.LayoutParams(-1,-2);
        params.bottomMargin=dp(12);page.addView(card,params);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14),dp(10),dp(14),dp(12));
        card.addView(box,-1,-2);return box;
    }
    private TextView line(LinearLayout parent,String value,boolean title){
        TextView t=new TextView(this);
        t.setTextAppearance(title?R.style.TextAppearance_TKSport_Title:R.style.TextAppearance_TKSport_Body);
        t.setText(value);t.setPadding(0,dp(4),0,dp(4));if(title && parent.getChildCount()==0) PanelStyle.heading(t,R.drawable.ic_people);
        parent.addView(t);
        return t;
    }
    private void button(LinearLayout parent,String label,Runnable action){
        MaterialButton b=new MaterialButton(this);b.setText(label);
        b.setOnClickListener(v->{if(!busy)action.run();});
        parent.addView(b,-1,-2);
    }
    private void confirm(String title,String message,String action,Callable<?> task){
        new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(message)
                .setNegativeButton(R.string.api_cancel,null)
                .setPositiveButton(R.string.api_confirm,(dialog,w)->model.run(action,task)).show();
    }
    private String date(String value){
        long instant=time(value);
        if(instant==0)return "";
        SimpleDateFormat fmt=new SimpleDateFormat("HH:mm · dd/MM/yyyy",Locale.ROOT);
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        return fmt.format(new Date(instant));
    }
    private String money(long value){return NumberFormat.getIntegerInstance(new Locale("vi","VN")).format(value)+" đ";}

    private void filters(){
        LinearLayout form=new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        Spinner sport=new Spinner(this),level=new Spinner(this);
        sport.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,sports));
        level.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,levels));
        sport.setSelection(sportFilter);level.setSelection(levelFilter);
        form.addView(sport,-1,dp(56));form.addView(level,-1,dp(56));
        new MaterialAlertDialogBuilder(this).setTitle("Lọc người chơi").setView(form)
                .setPositiveButton("Áp dụng",(d,w)->{
                    sportFilter=sport.getSelectedItemPosition();levelFilter=level.getSelectedItemPosition();
                    controls();load();
                }).setNeutralButton("Xóa lọc",(d,w)->{sportFilter=levelFilter=0;controls();load();})
                .setNegativeButton(R.string.api_cancel,null).show();
    }

    private boolean matches(JSONObject row){
        if(sportFilter==0&&levelFilter==0)return true;
        JSONArray profiles=row.optJSONArray("sportProfiles");
        if(profiles!=null)for(int i=0;i<profiles.length();i++){
            JSONObject p=profiles.optJSONObject(i);
            if(p==null)continue;
            String band=norm(p,"currentBand");
            if(!band.matches("[bp][1-5]"))continue;
            if(levelFilter>0&&band.charAt(1)-'0'!=levelFilter)continue;
            if(sportFilter==0||(sportFilter==2)==norm(p,"sportCode").contains("pickle"))return true;
        }
        return false;
    }

    private void member(JSONObject row){
        boolean request="requests".equals(mode),friend="friends".equals(mode);
        long player=row.optLong(request?"otherPlayerId":friend?"friendPlayerId":"playerId");
        long friendship=row.optLong("friendshipId");
        String title=field(row,request?"otherFullName":"fullName");
        String state=friend?"accepted":request?(row.optBoolean("isIncoming")?"pendingreceived":"pendingsent"):norm(row,"friendshipStatus");
        LinearLayout box=card();
        int unread=row.optInt("unreadCount");
        line(box,title+(unread>0?" · "+unread+" chưa đọc":""),true);
        if(!field(row,"bio").isEmpty())line(box,field(row,"bio"),false);
        JSONArray sports=row.optJSONArray("sportProfiles");
        if(sports!=null)for(int i=0;i<sports.length();i++){
            JSONObject sport=sports.optJSONObject(i);
            if(sport!=null)line(box,field(sport,"sportName")+" · "+SkillRepository.score(sport.optInt("currentScore",-1))+" "+field(sport,"currentBand"),false);
        }
        if(row.optInt("sharedSessionsCount")>0)line(box,"Đã chơi chung "+row.optInt("sharedSessionsCount")+" buổi",false);
        if(player<=0)return;
        button(box,"Xem hồ sơ",()->startActivity(new Intent(this,MemberActivity.class).putExtra("player",player)));
        switch(state){
            case "accepted":
                if(!field(row,"lastMessagePreview").isEmpty())line(box,field(row,"lastMessagePreview"),false);
                button(box,"Nhắn tin",()->startActivity(intent(this,"chat",player,title)));
                button(box,"Mời chơi",()->startActivity(intent(this,"eligible",player,title)));
                if(friend)button(box,"Hủy kết bạn",()->confirm("Hủy kết bạn","Ngừng kết bạn với "+title+"?","remove",()->repo.remove(player)));
                break;
            case "pendingreceived":
                if(friendship>0){
                    button(box,"Chấp nhận",()->model.run("respond",()->repo.respond(friendship,true)));
                    button(box,"Từ chối",()->confirm("Từ chối kết bạn",title,"respond",()->repo.respond(friendship,false)));
                }
                break;
            case "pendingsent":line(box,"Đã gửi yêu cầu kết bạn",false);break;
            default:button(box,"Kết bạn",()->confirm("Gửi lời mời kết bạn",title,"add",()->repo.connect(player)));
        }
    }

    private void chat(JSONArray rows){
        boolean incoming=false;
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row!=null&&!row.optBoolean("isMine")&&!row.optBoolean("isRead"))incoming=true;
        }
        String signature=rows.toString();
        if(!shown.equals(signature)){
            boolean bottom=shown.isEmpty()||!scroll.canScrollVertically(1);
            shown=signature;
            page.removeAllViews();
            if(rows.length()>=100)line(page,getString(R.string.community_chat_limit),false);
            if(rows.length()==0)line(page,"Bắt đầu cuộc trò chuyện với "+name,false);
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.optJSONObject(i);
                if(row==null)continue;
                boolean mine=row.optBoolean("isMine");
                LinearLayout box=card();
                MaterialCardView bubble=(MaterialCardView)box.getParent();
                LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)bubble.getLayoutParams();
                if(mine)params.setMarginStart(dp(46));else params.setMarginEnd(dp(46));
                bubble.setLayoutParams(params);
                if(mine)bubble.setCardBackgroundColor(getColor(R.color.tk_primary_container));
                String text=field(row,"content");
                JSONObject shared=sharedSession(text);
                if(shared!=null){
                    line(box,field(shared,"sport")+" · "+field(shared,"court"),true);
                    line(box,DisplayTime.date(field(shared,"date"))+" · "+field(shared,"time")
                            +"\n"+field(shared,"venue")+" · "+money(shared.optLong("price")),false);
                    button(box,"Xem buổi chơi",()->startActivityForResult(new Intent(this,BookingActivity.class)
                            .putExtra("session",shared.optLong("id")),2));
                    button(box,"Xem lời mời",()->startActivity(intent(this,mine?"sent":"invitations",0,"")));
                }else if(text.startsWith("[[TKSC_SESSION_INVITE:")){
                    line(box,"Lời mời tham gia buổi chơi",true);
                    button(box,"Xem lời mời",()->startActivity(intent(this,mine?"sent":"invitations",0,"")));
                }else line(box,text,false).setTextIsSelectable(true);
                TextView stamp=line(box,date(field(row,"createdAt"))+(mine&&row.optBoolean("isRead")?" · Đã xem":""),false);
                stamp.setTextAppearance(R.style.TextAppearance_TKSport_Caption);
            }
            if(bottom)scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
        }
        if(incoming&&active)model.run("read",()->repo.read(id));
    }

    private JSONObject sharedSession(String message){
        String prefix="[TKSC_SESSION:";
        int start=message.indexOf(prefix),end=message.lastIndexOf(']');
        if(start<0||end<=start+prefix.length())return null;
        try{
            JSONObject card=new JSONObject(message.substring(start+prefix.length(),end));
            return card.optLong("id")>0&&card.optLong("price",-1)>=0?card:null;
        }catch(JSONException invalid){return null;}
    }

    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==2&&result==RESULT_OK&&data!=null)
            startActivity(new Intent(this,TicketActivity.class).putExtra("order",data.getLongExtra("order",0)));
    }

    private void candidate(JSONObject row){
        LinearLayout box=card();
        boolean fromSession="candidates".equals(mode);
        long player=fromSession?row.optLong("playerId"):id;
        long session=fromSession?id:row.optLong("id");
        String title=fromSession?field(row,"name"):field(row,"courtName")+" · "+DisplayTime.date(field(row,"sessionDate"))+" · "+field(row,"timeLabel");
        line(box,title,true);
        if(fromSession&&!row.optBoolean("eligible")){
            line(box,field(row,"reason").isEmpty()?"Chưa đủ điều kiện":field(row,"reason"),false);
            return;
        }
        if(!fromSession&&(row.optInt("availableSlots")<=0||session(row,"startTime")<=System.currentTimeMillis())){
            line(box,"Đã hết chỗ hoặc đã bắt đầu",false);return;
        }
        if(!fromSession)line(box,field(row,"sportName")+" · "+money(row.optLong("priceVnd")),false);
        button(box,"Mời chơi",()->new MaterialAlertDialogBuilder(this).setTitle("Ai sẽ thanh toán?")
                .setItems(new String[]{"Người nhận tự trả","Tôi trả cho người nhận"},(d,index)->{
                    boolean pay=index==1;
                    confirm("Gửi lời mời chơi",name+"\n"+title+"\n"+(pay?"Bạn sẽ thanh toán cho người nhận.":"Người nhận tự thanh toán."),
                            "invite",()->repo.invite(session,player,pay,getIntent().getBooleanExtra("share",false)?row:null));
                }).setNegativeButton(R.string.api_cancel,null).show());
    }

    private void invitations(JSONObject data){
        long user=data.optLong("user"),venue=data.optLong("center");
        JSONArray rows=data.optJSONArray("items");
        if(rows==null)return;
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null)continue;
            boolean received=row.optLong("inviteeUserId")==user;
            if(received!="invitations".equals(mode))continue;
            long invitation=row.optLong("id"),center=row.optLong("venueId");
            boolean same=venue==center;
            String status=norm(row,"status");
            long now=System.currentTimeMillis();
            if("pending".equals(status)&&time(field(row,"expiresAt"))<=now)status="expired";
            LinearLayout box=card();
            String who=field(row,received?"inviter":"invitee");
            String payer=field(row,row.optLong("payerUserId")==row.optLong("inviterUserId")?"inviter":"invitee");
            line(box,who,true);
            String info=field(row,"sport")+" · "+DisplayTime.date(field(row,"date"))+" · "+DisplayTime.hour(field(row,"startsAt"))+"\n"+
                    field(row,"venue")+" · "+field(row,"court")+"\n"+money(row.optLong("amountVnd"))+" · Người trả: "+payer;
            line(box,info,false);
            if("pending".equals(status)){
                line(box,"Hạn trả lời "+date(field(row,"expiresAt")),false);
                if(received){
                    button(box,same?"Nhận lời và giữ chỗ":"Chuyển cơ sở và nhận lời",()->confirm("Xác nhận giữ chỗ",
                            info+(same?"":"\nBạn sẽ chuyển cơ sở trước khi nhận lời. Giỏ hàng cũ vẫn được lưu."),"accept",()->{
                                if(!same&&!model.repository.selectCenter(center))throw new IllegalStateException("Chưa đổi được cơ sở.");
                                return repo.reply(invitation,true);
                            }));
                    button(box,"Từ chối",()->confirm("Từ chối lời mời",who,"decline",()->repo.reply(invitation,false)));
                }
            }else if("accepted".equals(status)){
                String payment=norm(row,"paymentStatus");
                String deadline=field(row,"paymentDeadline");
                boolean pending="pending".equals(payment)&&time(deadline)>now;
                line(box,"Đã nhận lời · "+(pending?"Chờ thanh toán đến "+date(deadline):
                        "paid".equals(payment)?"Đã thanh toán":"cancelled".equals(payment)?"Đã hủy":
                        "review_required".equals(payment)?"Cần đối soát":"Hết hạn thanh toán"),false);
                if(pending&&row.optLong("payerUserId")==user&&row.optLong("orderId")>0)
                    button(box,"Thanh toán",()->startActivity(new Intent(this,TicketActivity.class).putExtra("order",row.optLong("orderId"))));
            }else line(box,"expired".equals(status)?"Đã hết hạn":"Đã từ chối",false);
            if(same)button(box,"Xem buổi chơi",()->startActivityForResult(new Intent(this,BookingActivity.class).putExtra("session",row.optLong("sessionId")),2));
        }
    }
}
