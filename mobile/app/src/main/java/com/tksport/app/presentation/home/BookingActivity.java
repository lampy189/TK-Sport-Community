package com.tksport.app.presentation.home;
import com.tksport.app.domain.model.DisplayTime;

import android.app.DatePickerDialog;
import com.tksport.app.data.repository.PlayerRepository;
import org.json.*;
import static com.tksport.app.domain.model.TicketRules.time;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tksport.app.R;
import com.tksport.app.presentation.common.PanelStyle;
import com.tksport.app.data.repository.ApiSportRepository;
import com.tksport.app.di.AppContainer;
import com.tksport.app.domain.model.ApiModels.*;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.common.*;
import java.text.*;
import java.util.*;

public final class BookingActivity extends AppCompatActivity {
    private RequestViewModel model;
    private FrameLayout body;
    private MaterialButton action;
    private TextView error;
    private final PlayerRepository extras=new PlayerRepository(AppContainer.API);
    private long id;
    private boolean late,guest;
    private String day;
    private boolean pickle,referee,busy;
    private int quantity=1;
    private final List<Card> chosen=new ArrayList<>();
    private final Calendar today=Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_booking);
        EdgeInsets.apply(this,R.id.booking_root);
        guest=GuestAccess.active(this);
        id=getIntent().getLongExtra("session",0);
        late=getIntent().getBooleanExtra("late",false);
        pickle=getIntent().getBooleanExtra("pickle",false);
        day=iso(today.get(Calendar.YEAR),today.get(Calendar.MONTH),today.get(Calendar.DAY_OF_MONTH));
        if(guest && id==0 && getIntent().hasExtra("day"))day=getIntent().getStringExtra("day");
        if(saved!=null) {
            day=saved.getString("date",day);
            pickle=saved.getBoolean("pickle");
            quantity=saved.getInt("quantity",1);
            referee=saved.getBoolean("referee");
        }
        MaterialToolbar bar=findViewById(R.id.booking_toolbar);
        GuestAccess.menu(this,bar);
        if(guest)bar.setTitle(id==0?"Đặt sân riêng":"Buổi chơi");
        else bar.setTitle(id==0?R.string.courts_title:R.string.detail_title);
        bar.setNavigationOnClickListener(v->{if(!busy) finish();});
        action=findViewById(R.id.booking_action);
        body=findViewById(R.id.booking_body);
        error=findViewById(R.id.booking_error);
        model=new ViewModelProvider(this,new RequestViewModel.Factory(AppContainer.REPOSITORY,AppContainer.IO)).get(RequestViewModel.class);
        model.state.observe(this,s->{
            if(s==null) return;
            busy=s.busy;
            findViewById(R.id.booking_progress).setVisibility(busy?View.VISIBLE:View.INVISIBLE);
            action.setEnabled(!busy);
            if(busy) { error.setText(""); body.setVisibility(View.INVISIBLE); return; }
            body.setVisibility(View.VISIBLE);
            if(s.unauthorized) {
                startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK|Intent.FLAG_ACTIVITY_NEW_TASK));
                finish(); return;
            }
            if(s.error!=null) {
                error.setText(s.error);
                body.removeAllViews();
                action.setText(R.string.api_refresh);
                action.setOnClickListener(v->load());
                return;
            }
            switch(s.action) {
                case "detail": detail((SessionDetail)s.value); break;
                case "courts": courts((List<Card>)s.value); break;
                case "exception":
                    Toast.makeText(this,R.string.exception_pending,Toast.LENGTH_SHORT).show();
                    load();
                    action.setEnabled(false);
                    break;
                case "book":
                    Payment p=(Payment)s.value;
                    setResult(RESULT_OK,new Intent().putExtra("order",p.id).putExtra("code",p.code).putExtra("amount",p.amount));
                    finish();
            }
        });
        if(model.state.getValue()==null) load();
    }

    private String iso(int y,int m,int d) { return String.format(Locale.ROOT,"%04d-%02d-%02d",y,m+1,d); }
    private String money(long n) { return NumberFormat.getIntegerInstance(new Locale("vi","VN")).format(n)+" đ"; }

    private void load() {
        if(id==0) {
            String date=day;
            model.run("courts",()->model.repository.courts(date));
        } else model.run("detail",()->{
            SessionDetail d=model.repository.sessionDetail(id);
            if(late||!d.session.slot.future()){
                model.cache.remove("offer");
                try{
                    JSONArray offers=extras.offers(id);
                    for(int i=0;i<offers.length();i++){
                        JSONObject offer=offers.getJSONObject(i);
                        if(offer.optLong("sessionId")==id)model.cache.put("offer",offer);
                    }
                }catch(Exception e){if(late||e instanceof com.tksport.app.domain.repository.ApiException && ((com.tksport.app.domain.repository.ApiException)e).status==401)throw e;}
            }
            String reason=d.session.slot.reason;
            if(!guest&&!reason.isEmpty()&&!reason.contains("khảo sát")&&!model.cache.containsKey("offer"))
                model.cache.put("exception",model.repository.exceptionStatus(id));
            return d;
        });
    }

    private void confirm(String message, Runnable submit) {
        if(guest){GuestAccess.login(this);return;}
        new MaterialAlertDialogBuilder(this).setTitle(R.string.booking_hold).setMessage(message)
                .setNegativeButton(R.string.booking_edit,null)
                .setPositiveButton(R.string.booking_hold,(d,w)->submit.run()).show();
    }

    private void detail(SessionDetail detail) {
        body.removeAllViews();
        getLayoutInflater().inflate(R.layout.dialog_session_detail,body,true);
        Card c=detail.session;
        if(guest)findViewById(R.id.invite_friend).setVisibility(View.GONE);
        findViewById(R.id.invite_friend).setEnabled(!guest&&c.open());
        findViewById(R.id.invite_friend).setOnClickListener(v->startActivityForResult(
                CommunityActivity.intent(this,"candidates",c.id,c.title),1));
        ((TextView)findViewById(R.id.detail_title)).setText(c.title);
        if(c.sport.toLowerCase(Locale.ROOT).contains("pickle"))
            ((ImageView)findViewById(R.id.detail_image)).setImageResource(R.drawable.illustration_racket);
        String info=c.detail+(detail.address.isEmpty()?"":"\n"+detail.address);
        if(!detail.band.isEmpty()) info+="\n"+getString(R.string.booking_band,detail.band);
        ((TextView)findViewById(R.id.detail_info)).setText(getString(R.string.booking_info,info,detail.occupied,detail.capacity,money(c.price)));
        ((TextView)findViewById(R.id.detail_players)).setText(detail.participants.isEmpty()?getString(R.string.booking_private):detail.participants);
        TextView players=findViewById(R.id.detail_players);
        LinearLayout panel=(LinearLayout)players.getParent();
        for(Map.Entry<Long,String> person:detail.publicPlayers.entrySet()){
            MaterialButton link=new MaterialButton(this);
            link.setText("Hồ sơ · "+person.getValue());
            link.setIconResource(R.drawable.ic_people);
            link.setOnClickListener(v->startActivity(GuestAccess.to(this,MemberActivity.class).putExtra("player",person.getKey())));
            panel.addView(link,-1,-2);
        }
        TextView total=findViewById(R.id.detail_total);
        if(!late&&c.reservable()&&c.slot.reason.isEmpty()){
            MaterialButton whole=new MaterialButton(this);
            whole.setIconResource(R.drawable.ic_court);
            whole.setText("Bao sân · "+money(c.price*detail.capacity));
            panel.addView(whole,panel.indexOfChild(total),new LinearLayout.LayoutParams(-1,-2));
            whole.setOnClickListener(v->{
                if(guest){GuestAccess.login(this);return;}
                CheckBox ref=new CheckBox(this);
                ref.setText("Cần trọng tài");
                new MaterialAlertDialogBuilder(this).setTitle("Bao riêng "+c.title)
                    .setMessage(c.detail+"\n"+detail.capacity+" chỗ · "+money(c.price*detail.capacity))
                    .setView(ref).setNegativeButton(R.string.api_cancel,null)
                    .setPositiveButton("Giữ sân",(d,w)->{
                        boolean request=ref.isChecked();
                        model.run("book",()->model.repository.reserve(Collections.singletonList(c),request));
                    }).show();
            });
        }
        JSONObject offer=(JSONObject)model.cache.get("offer");
        if(late||offer!=null){
            lateDetail(c,offer);
            return;
        }
        String reason=c.slot.reason;
        if(c.price<=0){
            findViewById(R.id.detail_quantity_row).setVisibility(View.GONE);
            total.setText("Buổi miễn phí chưa mở đăng ký trực tuyến.");
            action.setText(R.string.api_refresh);
            action.setOnClickListener(v->load());
            return;
        }
        if(guest&&detail.maxTickets()>0&&!detail.band.isEmpty()){
            MaterialButton exception=new MaterialButton(this);
            exception.setText("Đăng nhập để xin ngoại lệ trình độ");
            exception.setOnClickListener(v->GuestAccess.login(this));
            panel.addView(exception,-1,-2);
        }
        if(detail.maxTickets()==0||!reason.isEmpty()) {
            findViewById(R.id.detail_quantity_row).setVisibility(View.GONE);
            total.setText(detail.maxTickets()==0?getString(R.string.booking_closed):reason);
            action.setText(R.string.api_refresh);
            action.setOnClickListener(v->load());
            if(detail.maxTickets()==0) return;
            if(guest){loginAction();return;}
            if(reason.contains("khảo sát")) {
                action.setText(R.string.open_skills);
                action.setOnClickListener(v->startActivityForResult(new Intent(this,com.tksport.app.presentation.profile.SkillActivity.class),1));
            } else {
                String status=(String)model.cache.get("exception");
                if(status==null||status.isEmpty()) {
                    action.setText(R.string.exception_title);
                    action.setOnClickListener(v->exception());
                } else {
                    total.append("\n"+getString("Rejected".equalsIgnoreCase(status)?R.string.exception_declined:R.string.exception_pending));
                }
            }
            return;
        }
        NumberPicker picker=findViewById(R.id.detail_quantity);
        picker.setMinValue(1);
        picker.setMaxValue(detail.maxTickets());
        picker.setWrapSelectorWheel(false);
        quantity=Math.min(quantity,detail.maxTickets());
        picker.setValue(quantity);
        total.setText(getString(R.string.booking_total,money(c.price*quantity)));
        picker.setOnValueChangedListener((v,old,n)->{
            quantity=n;
            if(!guest)action.setText(getString(R.string.booking_action_total,n,money(c.price*n)));
            total.setText(getString(R.string.booking_total,money(c.price*n)));
        });
        if(guest){loginAction();return;}
        action.setText(getString(R.string.booking_action_total,quantity,money(c.price*quantity)));
        action.setOnClickListener(v->{
            int count=picker.getValue();
            confirm(c.title+"\n"+getString(R.string.booking_review,c.detail,count,money(c.price),money(c.price*count)),
                    ()->model.run("book",()->model.repository.register(id,count)));
        });
    }

    private void loginAction(){
        action.setText(R.string.guest_sign_in_buy);
        action.setOnClickListener(v->GuestAccess.login(this));
    }

    private void lateDetail(Card c,JSONObject offer){
        TextView total=findViewById(R.id.detail_total);
        TextView info=findViewById(R.id.detail_info);
        long end=offer==null?0:time(offer.optString("endsAt"));
        findViewById(R.id.detail_quantity_row).setVisibility(View.GONE);
        action.setText(R.string.api_refresh);
        action.setOnClickListener(v->load());
        if(offer==null||end<=System.currentTimeMillis()||offer.optInt("remaining")<1||offer.isNull("revision")
                ||offer.optBoolean("isPaused")||!offer.optBoolean("isOpen",true)){
            total.setText("Suất giờ lẻ không còn mở bán.");return;
        }
        long price=offer.optLong("priceVnd"),revision=offer.optLong("revision");
        SimpleDateFormat fmt=new SimpleDateFormat("HH:mm",Locale.ROOT);
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        info.setText(c.detail+"\nVé giờ lẻ đến "+fmt.format(new Date(end))+" · "+offer.optInt("remaining")
                +" suất\n"+money(price)+" / vé · Giá gốc "+money(offer.optLong("basePriceVnd")));
        if(!c.slot.reason.isEmpty()){
            total.setText(c.slot.reason);
            if(guest){loginAction();return;}
            if(c.slot.reason.contains("khảo sát")){
                action.setText(R.string.open_skills);
                action.setOnClickListener(v->startActivityForResult(new Intent(this,com.tksport.app.presentation.profile.SkillActivity.class),1));
            }else{
                action.setText(R.string.api_refresh);
            }
            return;
        }
        findViewById(R.id.detail_quantity_row).setVisibility(View.VISIBLE);
        NumberPicker picker=findViewById(R.id.detail_quantity);
        picker.setMinValue(1);picker.setMaxValue(offer.optInt("remaining"));picker.setWrapSelectorWheel(false);
        quantity=Math.min(quantity,picker.getMaxValue());picker.setValue(quantity);
        total.setText(getString(R.string.booking_total,money(quantity*price)));
        picker.setOnValueChangedListener((v,old,n)->{quantity=n;total.setText(getString(R.string.booking_total,money(n*price)));});
        if(guest){loginAction();return;}
        action.setText("Giữ chỗ và thanh toán");
        action.setOnClickListener(v->{
            int count=picker.getValue();
            confirm(c.title+" · "+count+" vé giờ lẻ\n"+money(count*price),()->{
                if(System.currentTimeMillis()>=end){load();return;}
                model.run("book",()->new Payment(extras.hold(id,revision,count),"","Pending","",count*price,false));
            });
        });
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==1) load();
    }

    private void exception() {
        EditText reason=new EditText(this);
        reason.setHint(R.string.exception_hint);
        reason.setFilters(new InputFilter[]{new InputFilter.LengthFilter(255)});
        reason.setText((String)model.cache.get("reason"));
        var dialog=new MaterialAlertDialogBuilder(this).setTitle(R.string.exception_title).setView(reason)
                .setNegativeButton(R.string.api_cancel,null).setPositiveButton(R.string.skill_send,null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            String text=reason.getText().toString().trim();
            if(text.isEmpty()) {reason.setError(getString(R.string.exception_hint));return;}
            model.cache.put("reason",text);
            dialog.dismiss();
            model.run("exception",()->model.repository.requestException(id,text));
        });
    }

    private void date() {
        String[] parts=day.split("-");
        DatePickerDialog picker=new DatePickerDialog(this,(v,y,m,d)->{
            day=iso(y,m,d);
            chosen.clear();
            model.cache.remove("selection");
            load();
        },Integer.parseInt(parts[0]),Integer.parseInt(parts[1])-1,Integer.parseInt(parts[2]));
        picker.getDatePicker().setMinDate(new GregorianCalendar(today.get(Calendar.YEAR),today.get(Calendar.MONTH),
                today.get(Calendar.DAY_OF_MONTH)).getTimeInMillis());
        picker.show();
    }

    private void courts(List<Card> slots) {
        body.removeAllViews();
        ScrollView scroll=new ScrollView(this);
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*getResources().getDisplayMetrics().density);
        content.setPadding(pad,0,pad,pad);
        scroll.addView(content);
        body.addView(scroll);
        MaterialButton dateButton=new MaterialButton(this);
        dateButton.setIconResource(R.drawable.ic_nav_sessions);
        dateButton.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        dateButton.setText(DisplayTime.date(day));
        dateButton.setOnClickListener(v->date());
        content.addView(dateButton,-1,-2);
        RadioGroup sports=new RadioGroup(this);
        sports.setOrientation(LinearLayout.HORIZONTAL);
        for(int name:new int[]{R.string.sport_badminton,R.string.sport_pickleball}) {
            RadioButton choice=new RadioButton(this);
            choice.setId(View.generateViewId());
            choice.setText(name);
            choice.setChecked(pickle==(name==R.string.sport_pickleball));
            choice.setOnClickListener(v->{
                boolean next=name==R.string.sport_pickleball;
                if(next==pickle)return;
                pickle=next; model.cache.remove("selection"); courts(slots);
            });
            sports.addView(choice);
        }
        content.addView(sports);
        TextView hint=new TextView(this);
        hint.setBackgroundResource(R.drawable.bg_mint);
        hint.setPadding(pad,pad,pad,pad);
        hint.setTextColor(getColor(R.color.tk_on_primary_container));
        hint.setText(R.string.court_hint);
        content.addView(hint);
        CheckBox ref=new CheckBox(this);
        ref.setText(R.string.referee_option);
        ref.setChecked(referee);
        ref.setOnCheckedChangeListener((v,checked)->referee=checked);
        content.addView(ref);
        chosen.clear();
        Set<Long> selected=(Set<Long>)model.cache.computeIfAbsent("selection",k->new HashSet<Long>());
        long court=-1;
        for(Card c:slots) {
            if(c.sport.toLowerCase(Locale.ROOT).contains("pickle")!=pickle) continue;
            if(c.slot.court!=court) {
                court=c.slot.court;
                TextView title=new TextView(this);
                title.setTextAppearance(R.style.TextAppearance_TKSport_Title);
                title.setPadding(0,pad,0,0);
                PanelStyle.heading(title,R.drawable.ic_court);
                title.setText(guest?c.title+" · "+c.detail.substring(c.detail.lastIndexOf('\n')+1):c.title);
                content.addView(title);
            }
            CheckBox check=new CheckBox(this);
            check.setMinHeight(pad*3);
            check.setEnabled(c.reservable());
            String label=DisplayTime.hour(c.slot.start)+" – "+DisplayTime.hour(c.slot.end)+"   ·   ";
            check.setText(getString(R.string.slot_option,label,check.isEnabled()?money(c.price*c.slot.capacity):getString(R.string.slot_closed)));
            if(check.isEnabled()&&selected.contains(c.id)) { chosen.add(c); check.setChecked(true); }
            check.setOnCheckedChangeListener((v,on)->{
                if(on) { chosen.add(c);selected.add(c.id); }
                else { chosen.remove(c);selected.remove(c.id); }
                updateQuote();
            });
            check.setMinimumHeight(pad*3);
            check.setBackgroundResource(R.drawable.bg_field);
            LinearLayout.LayoutParams slotParams=new LinearLayout.LayoutParams(-1,-2);
            slotParams.topMargin=pad/2;
            content.addView(check,slotParams);
        }
        if(court<0) {
            TextView empty=new TextView(this);
            PanelStyle.empty(empty,R.drawable.ic_court);
            empty.setText(R.string.court_none);
            content.addView(empty);
        }
        updateQuote();
    }

    private void updateQuote() {
        error.setText("");
        action.setEnabled(false);
        action.setText(R.string.court_select);
        if(chosen.isEmpty()) return;
        try {
            List<Card> snapshot=new ArrayList<>(chosen);
            snapshot.sort(Comparator.comparing(c->c.slot.start));
            long total=ApiSportRepository.quote(snapshot);
            action.setEnabled(true);
            if(guest){
                action.setText(getString(R.string.guest_sign_in_book)+" · "+money(total));
                action.setOnClickListener(v->GuestAccess.login(this));return;
            }
            action.setText(getString(R.string.booking_total,money(total)));
            action.setOnClickListener(v->{
                Card first=snapshot.get(0),last=snapshot.get(snapshot.size()-1);
                boolean requestRef=referee;
                String details=first.title+" · "+DisplayTime.date(day)+"\n"+DisplayTime.hour(first.slot.start)+" – "+DisplayTime.hour(last.slot.end)
                        +"\n"+(requestRef?"Có yêu cầu trọng tài":"Không yêu cầu trọng tài")+"\n"+money(total);
                confirm(details,()->model.run("book",()->model.repository.reserve(snapshot,requestRef)));
            });
        } catch(IllegalArgumentException invalid) { error.setText(invalid.getMessage()); }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString("date",day);
        out.putBoolean("pickle",pickle);
        out.putBoolean("referee",referee);
        out.putInt("quantity",quantity);
        super.onSaveInstanceState(out);
    }
}
