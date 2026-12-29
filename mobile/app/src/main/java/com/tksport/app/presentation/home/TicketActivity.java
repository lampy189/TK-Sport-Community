package com.tksport.app.presentation.home;
import com.tksport.app.domain.model.DisplayTime;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.zxing.*;
import com.google.zxing.qrcode.QRCodeWriter;
import com.tksport.app.R;
import com.tksport.app.presentation.common.PanelStyle;
import com.tksport.app.data.repository.TicketRepository;
import com.tksport.app.data.repository.TicketRepository.Action;
import com.tksport.app.di.AppContainer;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.common.*;
import org.json.*;
import java.text.*;
import java.util.*;
import static com.tksport.app.domain.model.TicketRules.*;

public final class TicketActivity extends AppCompatActivity {
    private final TicketRepository repo=new TicketRepository(AppContainer.API);
    private final Handler clock=new Handler(Looper.getMainLooper());
    private RequestViewModel model;
    private LinearLayout page;
    private TextView notice,countdown;
    private long order,ticket,expiry,nextPoll,qrDeadline;
    private String lastQr;
    private Bitmap lastBitmap;
    private boolean busy,poll,started;
    private int filter;
    private final String[] tabs={"Tất cả","Chờ thanh toán","Sắp tới","Sự cố sân","Đã chơi","Đã hủy và khác"};

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_tickets);
        EdgeInsets.apply(this,R.id.ticket_root);
        order=getIntent().getLongExtra("order",0);
        ticket=getIntent().getLongExtra("ticket",0);
        if(saved!=null) filter=saved.getInt("filter");
        MaterialToolbar bar=findViewById(R.id.ticket_toolbar);
        bar.setTitle(order>0?"Thanh toán":ticket>0?"Chi tiết vé":"Vé của tôi");
        bar.setNavigationOnClickListener(v->finish());
        page=findViewById(R.id.ticket_content);
        notice=findViewById(R.id.ticket_notice);
        findViewById(R.id.ticket_refresh).setOnClickListener(v->load(true));
        model=new ViewModelProvider(this,new RequestViewModel.Factory(AppContainer.REPOSITORY,AppContainer.IO)).get(RequestViewModel.class);
        model.state.observe(this,this::receive);
        if(model.state.getValue()==null && page.getChildCount()==0) load(false);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("filter",filter);
        super.onSaveInstanceState(out);
    }

    private void load(boolean refresh) {
        if(busy)return;
        nextPoll=SystemClock.elapsedRealtime()+12000;
        if(order>0) model.run("order",()->repo.order(order,refresh));
        else model.run("tickets",repo::tickets);
    }

    private void receive(RequestViewModel.State s) {
        if(s==null)return;
        busy=s.busy;
        findViewById(R.id.ticket_progress).setVisibility(busy?View.VISIBLE:View.INVISIBLE);
        findViewById(R.id.ticket_refresh).setEnabled(!busy);
        if(busy)return;
        if(s.unauthorized) {
            startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK|Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();return;
        }
        if(s.error!=null) {
            notice.setText(s.error);
            page.removeAllViews(); countdown=null;
            poll=false;
            return;
        }
        notice.setText("");
        switch(s.action) {
            case "order": displayOrder((JSONObject)s.value);break;
            case "tickets": displayTickets((List<JSONObject>)s.value);break;
            case "process":
                model.cache.put("link",s.value);
                load(((String)s.value).isEmpty());
                break;
            case "options":
                if(page.getChildCount()==0) {load(false); return;}
                model.consume();
                options((JSONArray)s.value);
                break;
            case "review":
                model.cache.remove("link");
                model.cache.remove("reviewNote");
                Toast.makeText(this,"Đã gửi yêu cầu kiểm tra thanh toán.",Toast.LENGTH_LONG).show();
                load(false);
                break;
            case "submit":
                Toast.makeText(this,"Đã ghi nhận. Kiểm tra trạng thái vé mới nhất.",Toast.LENGTH_LONG).show();
                page.removeAllViews();
                load(false);
                break;
        }
    }

    private final Runnable tick=new Runnable() {
        @Override public void run() {
            if(qrDeadline>0 && System.currentTimeMillis()>=qrDeadline) {
                page.removeAllViews();
                qrDeadline=0;
                if(!busy) load(false);
            }
            if(countdown!=null) {
                long seconds=Math.max(0,(expiry-System.currentTimeMillis()+999)/1000);
                countdown.setText(String.format(Locale.ROOT,"Còn %02d:%02d để thanh toán",seconds/60,seconds%60));
                if(seconds==0) {
                    countdown=null;poll=false;page.removeAllViews();
                    if(!busy) load(true);
                }
            }
            if(!busy && poll && SystemClock.elapsedRealtime()>=nextPoll) load(order>0);
            clock.postDelayed(this,1000);
        }
    };

    @Override protected void onResume() {
        super.onResume();
        if(started) load(true);
        started=true;
        clock.post(tick);
    }

    @Override protected void onPause() {
        clock.removeCallbacks(tick);
        super.onPause();
    }

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private String money(long amount){return NumberFormat.getIntegerInstance(new Locale("vi","VN")).format(amount)+" đ";}
    private TextView line(LinearLayout parent,String value,boolean title) {
        TextView view=new TextView(this);
        view.setTextAppearance(title?R.style.TextAppearance_TKSport_Title:R.style.TextAppearance_TKSport_Body);
        view.setText(value);
        view.setPadding(0,dp(5),0,dp(5));
        if(title && parent.getChildCount()==0) PanelStyle.heading(view,R.drawable.ic_ticket);
        parent.addView(view);
        return view;
    }

    private void button(LinearLayout parent,String text,Runnable run) {
        MaterialButton b=new MaterialButton(this);
        b.setText(text);
        b.setOnClickListener(v->{if(!busy)run.run();});
        parent.addView(b,-1,-2);
    }

    private LinearLayout card() {
        MaterialCardView card=new MaterialCardView(this);
        LinearLayout.LayoutParams box=new LinearLayout.LayoutParams(-1,-2);
        box.bottomMargin=dp(12);
        page.addView(card,box);
        LinearLayout inner=new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(16),dp(10),dp(16),dp(14));
        card.addView(inner,-1,-2);
        return inner;
    }

    public static Bitmap encodeQr(String value) throws WriterException {
        var matrix=new QRCodeWriter().encode(value,BarcodeFormat.QR_CODE,600,600);
        int size=matrix.getWidth();
        int[] pixels=new int[size*size];
        for(int y=0;y<size;y++) for(int x=0;x<size;x++) pixels[y*size+x]=matrix.get(x,y)?0xff000000:0xffffffff;
        return Bitmap.createBitmap(pixels,size,size,Bitmap.Config.ARGB_8888);
    }

    private void qr(LinearLayout parent,String value,String description) {
        ImageView image=new ImageView(this);
        image.setContentDescription(description);
        parent.addView(image,-1,dp(228));
        if(value.equals(lastQr)&&lastBitmap!=null) {image.setImageBitmap(lastBitmap);return;}
        AppContainer.IMAGES.execute(()->{
            try {
                Bitmap bitmap=encodeQr(value);
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing())return;
                    lastQr=value;lastBitmap=bitmap;
                    image.setImageBitmap(bitmap);
                });
            } catch(Exception invalid) {runOnUiThread(()->image.setVisibility(View.GONE));}
        });
    }

    private String label(String code) {
        switch(code) {
            case "pending":return "Chờ thanh toán";
            case "paid":return "Đã thanh toán";
            case "confirmed":return "Vé hợp lệ";
            case "cancelled":return "Đã hủy";
            case "expired":return "Đã hết hạn";
            case "failed":return "Thanh toán thất bại";
            case "review_required":return "Cần đối soát";
            case "venue_issue":return "Sự cố sân";
            case "checkedin":return "Đã check-in";
            case "completed":return "Đã kết thúc";
            case "processing":return "Đang xử lý";
            case "invalidated":return "Vé mất hiệu lực";
            case "exchanged":return "Đã đổi vé";
            case "requested":return "Đã yêu cầu";
            case "approved":return "Đã duyệt";
            case "rejected":return "Đã từ chối";
            case "refunded":return "Đã hoàn tiền";
            default:return code;
        }
    }

    private void displayOrder(JSONObject data) {
        poll=false;countdown=null;
        page.removeAllViews();
        String status=norm(data,"status");
        expiry=time(field(data,"expiresAt"));
        JSONArray payments=data.optJSONArray("payments");
        JSONObject latest=payments==null?null:payments.optJSONObject(0);
        String payment=latest==null?"":norm(latest,"status");
        if(status.equals("pending")) {
            if(payment.equals("review_required")) status="review_required";
            else if(expiry<=System.currentTimeMillis()) status="expired";
        }
        LinearLayout box=card();
        line(box,label(status),true);
        line(box,"Đơn "+field(data,"orderCode"),false);
        line(box,money(data.optLong("totalAmount")),true);
        JSONArray seats=data.optJSONArray("tickets");
        Set<Long> sessions=new HashSet<>();
        if(seats!=null) for(int i=0;i<seats.length();i++) {
            JSONObject t=seats.optJSONObject(i);
            if(t!=null&&sessions.add(t.optLong("sessionId"))) line(box,summary(t),false);
        }
        if(status.equals("pending")) {
            poll=true;
            countdown=line(box,"Đang chờ thanh toán",true);
            SimpleDateFormat fmt=new SimpleDateFormat("HH:mm • dd/MM/yyyy",Locale.ROOT);
            fmt.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
            line(box,"Hạn thanh toán "+fmt.format(new Date(expiry))+" (giờ Việt Nam)",false);
            if(payment.equals("failed")) {
                model.cache.remove("link");
                line(box,"Lần thanh toán trước không thành công.",false);
            }
            String url=(String)model.cache.get("link");
            if(url==null||url.isEmpty()) {
                button(page,"Tạo liên kết thanh toán payOS",()->{
                    if(System.currentTimeMillis()>=expiry) load(true);
                    else model.run("process",()->repo.process(order));
                });
            } else {
                line(box,"Quét bằng camera để mở trang thanh toán payOS",false);
                qr(box,url,"QR mở trang thanh toán payOS");
                button(page,"Mở payOS",()->{
                    if(System.currentTimeMillis()>=expiry) {load(true);return;}
                    try {startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));}
                    catch(android.content.ActivityNotFoundException e){notice.setText(R.string.ticket_browser_missing);}
                });
            }
            line(page,"Nếu đã chuyển tiền, hãy chờ hệ thống xác nhận trước khi thử lại.",false);
        } else {
            model.cache.remove("link");
            if(status.equals("review_required")) line(page,"Đơn đang chờ kiểm tra. Vui lòng không chuyển tiền thêm.",false);
        }
        if(latest!=null && (Arrays.asList("processing","failed","expired").contains(status)
                || status.equals("pending") && Arrays.asList("pending","failed").contains(payment)))
            button(page,"Đã trả tiền nhưng chưa nhận vé?",this::review);
        button(page,"Vé của tôi",()->startActivity(new Intent(this,TicketActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)));
    }

    private void review() {
        EditText input=new EditText(this);
        input.setHint("Mô tả giao dịch, thời gian và số tiền");
        input.setMinLines(3);
        input.setMaxLines(6);
        input.setText((String)model.cache.get("reviewNote"));
        var dialog=new MaterialAlertDialogBuilder(this).setTitle("Kiểm tra thanh toán")
                .setMessage("Không nhập mật khẩu, mã OTP hoặc số thẻ.")
                .setView(input).setNegativeButton(R.string.api_cancel,null)
                .setPositiveButton("Gửi yêu cầu",null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            String note=input.getText().toString().trim();
            if(note.length()<10||note.length()>1000){input.setError("Nhập từ 10 đến 1.000 ký tự");return;}
            if(busy){input.setError("Đang cập nhật đơn, vui lòng thử lại.");return;}
            model.cache.put("reviewNote",note);
            dialog.dismiss();
            model.run("review",()->repo.review(order,note));
        });
    }

    private String summary(JSONObject t) {
        return DisplayTime.date(field(t,"sessionDate"))+"  ·  "+shortTime(t,"startTime")+" – "+shortTime(t,"endTime")
                +"\n"+field(t,"courtName")+" · "+field(t,"venueName");
    }
    private String shortTime(JSONObject t,String key) {
        String value=field(t,key);
        return value.substring(0,Math.min(5,value.length()));
    }

    private int category(String state) {
        switch(state) {
            case "pending":return 1;
            case "confirmed":return 2;
            case "venue_issue":return 3;
            case "checkedin":case "completed":return 4;
            default:return 5;
        }
    }

    private void displayTickets(List<JSONObject> tickets) {
        page.removeAllViews();
        long now=System.currentTimeMillis();
        if(ticket>0) {
            for(JSONObject row:tickets) if(row.optLong("id")==ticket) {
                details(row,tickets,now);return;
            }
            line(page,"Không tìm thấy vé trong tài khoản này.",false);
            return;
        }
        Spinner spinner=new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,tabs));
        spinner.setSelection(filter);
        page.addView(spinner,-1,dp(52));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> p) {}
            public void onItemSelected(AdapterView<?> p,View v,int index,long id) {
                if(filter!=index && p.getParent()!=null) {filter=index; displayTickets(tickets);}
            }
        });
        tickets.sort(Comparator.comparingInt((JSONObject t)->category(state(t,now)))
                .thenComparingLong(t->session(t,"startTime")*(category(state(t,now))>=4?-1:1)));
        for(JSONObject t:tickets) {
            String status=state(t,now);
            if(filter!=0&&category(status)!=filter)continue;
            LinearLayout box=card();
            line(box,field(t,"sportName")+" · "+label(status),true);
            line(box,summary(t),false);
            line(box,field(t,"orderCode")+" · Vé #"+t.optLong("id"),false);
            button(box,"Xem vé",()->startActivity(new Intent(this,TicketActivity.class).putExtra("ticket",t.optLong("id"))));
        }
        if(page.getChildCount()==1) line(page,"Chưa có vé trong mục này.",false);
    }

    private void details(JSONObject t,List<JSONObject> tickets,long now) {
        String status=state(t,now);
        poll=Arrays.asList("pending","processing","confirmed","venue_issue").contains(status);
        LinearLayout box=card();
        line(box,field(t,"sportName")+" · "+label(status),true);
        line(box,summary(t),false);
        line(box,"Vé #"+ticket+" · "+field(t,"orderCode"),false);
        line(box,"Người chơi "+field(t,"holderName")+"\nNgười thanh toán "+field(t,"payerName"),false);
        line(box,money(t.optLong("amountVnd"))+" / vé",true);
        qrDeadline=0;
        String code=checkIn(t,now);
        if(!code.isEmpty()) {
            qrDeadline=session(t,"endTime");
            if("remaining".equals(norm(t,"ticketKind"))&&!t.isNull("validUntil"))
                qrDeadline=Math.min(qrDeadline,time(field(t,"validUntil")));
            qr(box,code,"Mã check-in");
            line(box,code,true);
            line(box,field(t,"groupCode").isEmpty()?"Xuất trình tại sân.":"Mã chung của nhóm. Mỗi lần xác nhận dùng một lượt.",false);
        }
        button(page,getString(R.string.support_title),()->startActivity(new Intent(this,SupportActivity.class).putExtra("ticket",ticket)));
        boolean whole=t.optBoolean("wholeCourt");
        if(whole) line(box,"Đặt sân riêng · Không cần check-in",false);
        if(!field(t,"refundStatus").isEmpty()) {
            String refund=label(norm(t,"refundStatus"));
            line(box,"Hoàn tiền · "+refund+(t.isNull("refundAmountVnd")?"":" · "+money(t.optLong("refundAmountVnd"))),false);
        }
        if(t.optBoolean("canManage") && t.optLong("orderId")>0 && Arrays.asList("expired","processing","failed").contains(status))
            button(page,"Kiểm tra đơn thanh toán",()->startActivity(new Intent(this,TicketActivity.class).putExtra("order",t.optLong("orderId"))));
        if(status.equals("pending")&&t.optBoolean("canManage"))
            button(page,"Thanh toán đơn",()->startActivity(new Intent(this,TicketActivity.class).putExtra("order",t.optLong("orderId"))));
        if(cancel(t,tickets,now)) {
            String text=whole?"Hủy toàn bộ đơn đặt sân":"Hủy vé #"+ticket;
            button(page,text,()->confirm(text,status.equals("confirmed")?
                    "Chỗ sẽ được trả lại. Yêu cầu hoàn tiền sẽ được xử lý cho người thanh toán.":"Chỗ đã giữ sẽ được trả lại.",
                    Action.CANCEL,ticket,0));
        } else if(status.equals("confirmed")&&t.optBoolean("canManage")) {
            line(box,"Vé đã thanh toán chỉ có thể hủy ít nhất 12 giờ trước khi bắt đầu và khi không có yêu cầu đang xử lý.",false);
        }
        if(status.equals("venue_issue")) line(box,"Không thể check-in. "+field(t,"venueIssue"),false);
        if(resolve(t,now)) {
            long change=t.optLong("pendingChangeId");
            if(change>0) {
                line(box,"Đang chờ xử lý đổi buổi.",false);
                button(page,"Rút yêu cầu đổi",()->confirm("Rút yêu cầu đổi","Giữ vé hiện tại?",Action.WITHDRAW,change,0));
            } else {
                button(page,"Đổi buổi chơi",()->model.run("options",()->repo.options(ticket)));
                button(page,"Yêu cầu hoàn tiền",()->confirm("Yêu cầu hoàn tiền","Vé sẽ bị hủy ngay. Số tiền "+money(t.optLong("amountVnd"))+" được yêu cầu hoàn cho người thanh toán. Nhân viên xác nhận riêng sau khi chuyển tiền.",Action.REFUND,ticket,0));
            }
        }
        JSONArray history=t.optJSONArray("history");
        if(history!=null&&history.length()>0) {
            line(page,"Lịch sử vé",true);
            for(int i=0;i<history.length();i++) line(page,field(history.optJSONObject(i),"label"),false);
        }
    }

    private void options(JSONArray options) {
        List<String> labels=new ArrayList<>();
        List<JSONObject> choices=new ArrayList<>();
        for(int i=0;i<options.length();i++) {
            JSONObject row=options.optJSONObject(i);
            if(row==null||row.optInt("available")<=0)continue;
            long difference=row.optLong("differenceVnd");
            labels.add(DisplayTime.date(field(row,"sessionDate"))+" · "+shortTime(row,"startTime")+" – "+shortTime(row,"endTime")
                    +"\n"+field(row,"court")+" · "+money(row.optLong("priceVnd"))
                    +"\n"+(difference>0?"Bù thêm "+money(difference):difference<0?"Hoàn lại "+money(-difference):"Không chênh lệch"));
            choices.add(row);
        }
        if(labels.isEmpty()) {notice.setText(R.string.ticket_no_option);return;}
        new MaterialAlertDialogBuilder(this).setTitle("Chọn buổi thay thế")
                .setItems(labels.toArray(new String[0]),(d,index)->confirm("Gửi yêu cầu đổi buổi",
                        labels.get(index)+"\nChỗ mới chỉ được xác nhận sau khi xử lý thành công.",
                        Action.CHANGE,ticket,choices.get(index).optLong("id")))
                .setNegativeButton(R.string.api_cancel,null).show();
    }

    private void confirm(String title,String message,Action action,long id,long target) {
        new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(message)
                .setNegativeButton(R.string.api_cancel,null)
                .setPositiveButton(R.string.api_confirm,(d,w)->{
                    if(busy) {notice.setText(R.string.ticket_check_again);return;}
                    model.run("submit",()->repo.submit(action,id,target));
                }).show();
    }
}
