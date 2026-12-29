package com.tksport.app.presentation.home;

import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tksport.app.R;
import com.tksport.app.presentation.common.PanelStyle;
import com.tksport.app.data.repository.SupportRepository;
import com.tksport.app.di.AppContainer;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.common.*;
import org.json.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import static com.tksport.app.domain.model.TicketRules.*;

public final class SupportActivity extends AppCompatActivity {
    private final SupportRepository repo=new SupportRepository(AppContainer.API);
    private final String[] categories={null,"payment","court","flood","refund","other"};
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable poll=()->refresh();
    private RequestViewModel model;
    private LinearLayout history;
    private ScrollView scroll;
    private EditText input;
    private Spinner type;
    private TextView notice,attach;
    private long ticket;
    private boolean active,busy;
    private String displayed="";
    private boolean guest;
    private static final class Turn {
        final String question;
        final JSONObject answer;
        Turn(String question,JSONObject answer){this.question=question;this.answer=answer;}
    }
    private List<Turn> conversation;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_support);
        EdgeInsets.apply(this,R.id.support_root);
        guest=GuestAccess.active(this);
        ticket=guest?0:getIntent().getLongExtra("ticket",0);
        model=new ViewModelProvider(this,new RequestViewModel.Factory(AppContainer.REPOSITORY,AppContainer.IO)).get(RequestViewModel.class);
        conversation=(List<Turn>)model.cache.computeIfAbsent("history",k->new ArrayList<Turn>());
        MaterialToolbar bar=findViewById(R.id.support_bar);
        GuestAccess.menu(this,bar);
        bar.setNavigationOnClickListener(v->finish());
        bar.setTitle(ticket==0?getString(R.string.assistant_title):"Hỗ trợ vé #"+ticket);
        history=findViewById(R.id.support_history);
        scroll=findViewById(R.id.support_scroll);
        input=findViewById(R.id.support_input);
        type=findViewById(R.id.support_type);
        notice=findViewById(R.id.support_notice);
        attach=findViewById(R.id.support_attach);
        TextView reload=findViewById(R.id.support_refresh);
        var chooser=registerForActivityResult(new ActivityResultContracts.GetContent(),uri->{
            if(uri!=null)model.run("image",()->prepare(uri));
        });
        if(ticket==0){
            type.setVisibility(View.GONE);
            attach.setVisibility(View.GONE);
            reload.setText(R.string.support_new);
            input.setHint(R.string.support_question);
            reload.setOnClickListener(v->{conversation.clear();model.cache.remove("context");model.consume();((TextView)findViewById(R.id.support_send)).setText(R.string.skill_send);notice.setText("");input.setText("");renderChat();});
            renderChat();
        }else{
            type.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
                public void onItemSelected(AdapterView<?> p,View v,int index,long id){
                    input.setHint(index==0?R.string.message_hint:R.string.support_report_hint);
                }
                public void onNothingSelected(AdapterView<?> p){}
            });
            reload.setOnClickListener(v->refresh());
            attach.setOnClickListener(v->{
                if(model.cache.containsKey("photo"))clearPhoto();else chooser.launch("image/*");
            });
            preview();
        }
        findViewById(R.id.support_send).setOnClickListener(v->send());
        model.state.observe(this,this::receive);
        if(ticket>0&&model.state.getValue()==null)refresh();
    }

    private void refresh(){if(!busy&&ticket>0)model.run("messages",()->repo.messages(ticket));}
    private void schedule(){
        handler.removeCallbacks(poll);
        if(active&&ticket>0)handler.postDelayed(poll,15000);
    }
    @Override protected void onResume(){super.onResume();active=true;schedule();}
    @Override protected void onPause(){active=false;handler.removeCallbacks(poll);super.onPause();}

    private void send(){
        String text=input.getText().toString().trim();
        if(ticket==0){
            if(text.length()<2||text.length()>1200){input.setError("Câu hỏi cần từ 2 đến 1200 ký tự.");return;}
            JSONObject context=(JSONObject)model.cache.get("context");
            model.cache.put("question",text);
            model.run("ask",()->repo.ask(text,context,guest));
        }else{
            String category=categories[type.getSelectedItemPosition()];
            String photo=(String)model.cache.get("photo");
            if(category!=null&&(text.length()<10||text.length()>1800)){input.setError(getString(R.string.support_report_hint));return;}
            if(text.isEmpty()&&photo==null){input.setError(getString(R.string.message_hint));return;}
            Runnable submit=()->model.run(category==null?"send":"report",()->repo.send(ticket,text,category,photo));
            if(category==null)submit.run();
            else new MaterialAlertDialogBuilder(this).setTitle(type.getSelectedItem().toString())
                    .setMessage("Gửi báo cáo về vé #"+ticket+" cho nhân viên hỗ trợ?")
                    .setNegativeButton(R.string.api_cancel,null)
                    .setPositiveButton(R.string.skill_send,(d,w)->submit.run()).show();
        }
    }

    private void receive(RequestViewModel.State s){
        if(s==null)return;
        busy=s.busy;
        findViewById(R.id.support_progress).setVisibility(busy?View.VISIBLE:View.INVISIBLE);
        for(int id:new int[]{R.id.support_send,R.id.support_attach,R.id.support_refresh,R.id.support_type,R.id.support_input})
            findViewById(id).setEnabled(!busy||s.action.equals("messages")&&id==R.id.support_input);
        if(busy)return;
        if(s.unauthorized){
            startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();return;
        }
        if(s.error!=null){
            notice.setText("image".equals(s.action)?getString(R.string.support_image_error):s.error);
            if("ask".equals(s.action))((TextView)findViewById(R.id.support_send)).setText(R.string.assistant_retry);
            schedule();return;
        }
        notice.setText("");
        switch(s.action){
            case "ask":
                ((TextView)findViewById(R.id.support_send)).setText(R.string.skill_send);
                JSONObject answer=(JSONObject)s.value;
                if(answer.optJSONObject("context")!=null)model.cache.put("context",answer.optJSONObject("context"));
                else model.cache.remove("context");
                if(conversation.size()>=10)conversation.remove(0);
                conversation.add(new Turn((String)model.cache.get("question"),answer));
                model.consume();input.setText("");renderChat();break;
            case "messages":renderMessages((JSONArray)s.value);break;
            case "image":
                Object[] image=(Object[])s.value;
                model.cache.put("photo",image[0]);model.cache.put("preview",image[1]);preview();model.consume();break;
            default:
                Toast.makeText(this,"report".equals(s.action)?R.string.support_report_sent:R.string.support_sent,Toast.LENGTH_SHORT).show();
                clearPhoto();input.setText("");type.setSelection(0);model.consume();refresh();break;
        }
        schedule();
    }

    private String answerText(JSONObject data){
        StringBuilder result=new StringBuilder(field(data,"answer"));
        if(guest){
            String mode=field(data,"mode");
            if("live".equals(mode))result.append("\n\nDữ liệu trực tiếp");
            if("reference".equals(mode))result.append("\n\nTrích dẫn tài liệu");
            if("unavailable".equals(mode))result.append("\n\nChưa kết nối được nguồn dữ liệu");
            long instant=time(field(data,"retrievedAt"));
            if(instant>0){
                SimpleDateFormat fmt=new SimpleDateFormat("HH:mm dd/MM/yyyy",Locale.ROOT);
                fmt.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
                result.append("\nTra cứu lúc ").append(fmt.format(new Date(instant)));
            }
        }
        if(!field(data,"notice").isEmpty())result.append("\n\n").append(field(data,"notice"));
        JSONArray sources=data.optJSONArray("sources");
        if(sources!=null&&sources.length()>0){
            result.append("\n\nNguồn tham khảo");
            for(int i=0;i<sources.length();i++){
                JSONObject source=sources.optJSONObject(i);
                if(source!=null)result.append("\n• ").append(field(source,"title")).append(" ").append(field(source,"reference")).append("\n").append(field(source,"excerpt"));
            }
        }
        JSONObject contact=data.optJSONObject("bookingContact");
        if(contact!=null)result.append("\n\n").append(field(contact,"draft"));
        return result.toString();
    }

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout bubble(boolean mine,String author,String value){
        MaterialCardView card=new MaterialCardView(this);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        if(mine){p.setMarginStart(dp(38));card.setCardBackgroundColor(getColor(R.color.tk_primary_container));}
        else p.setMarginEnd(dp(20));
        p.bottomMargin=dp(12);
        history.addView(card,p);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14),dp(12),dp(14),dp(12));
        card.addView(box,-1,-2);
        TextView by=new TextView(this);
        by.setTextAppearance(R.style.TextAppearance_TKSport_Caption);
        PanelStyle.heading(by,mine?R.drawable.ic_nav_profile:ticket==0?R.drawable.ic_spark:R.drawable.ic_people);
        by.setText(author);
        box.addView(by);
        if(!value.isEmpty()){
            TextView content=new TextView(this);
            content.setTextAppearance(R.style.TextAppearance_TKSport_Body);
            content.setText(value);content.setTextIsSelectable(true);content.setPadding(0,dp(6),0,0);
            box.addView(content);
        }
        return box;
    }
    private void bottom(){scroll.post(()->scroll.scrollTo(0,history.getHeight()));}

    private void renderChat(){
        history.removeAllViews();
        if(conversation.isEmpty()){
            bubble(false,"TK Sport",guest?"Bạn có thể hỏi về lịch chơi, giá vé hoặc cách liên hệ sân. Đăng nhập để hỏi về tài khoản cá nhân.":"Bạn muốn tìm buổi chơi hay kiểm tra vé? Chọn một câu hỏi hoặc nhập nội dung bên dưới.");
            for(String question:guest?new String[]{"Hôm nay có buổi cầu lông nào còn chỗ?","Giá vé Pickleball là bao nhiêu?","Liên hệ sân để đặt chỗ thế nào?"}:new String[]{"Hôm nay có buổi cầu lông nào còn chỗ?","Tôi có vé nào sắp tới?","Tôi có đơn nào chưa thanh toán?","Chính sách hoàn tiền như thế nào?"}){
                MaterialButton b=new MaterialButton(this);
                b.setText(question);
                b.setOnClickListener(v->{if(!busy){input.setText(question);input.setSelection(question.length());}});
                history.addView(b,-1,-2);
            }
        }
        for(Turn turn:conversation){
            bubble(true,"Bạn",turn.question);
            LinearLayout box=bubble(false,"TK Sport",answerText(turn.answer));
            if(guest&&"login_required".equals(field(turn.answer,"mode"))){
                MaterialButton login=new MaterialButton(this);
                login.setText("Đăng nhập để xem thông tin của tôi");
                login.setOnClickListener(v->GuestAccess.login(this));
                box.addView(login,-1,-2);
            }
            JSONObject contact=turn.answer.optJSONObject("bookingContact");
            if(contact!=null)contactActions(box,contact);
        }
        if(!conversation.isEmpty())bottom();
    }

    private void contactActions(LinearLayout box,JSONObject contact){
        String draft=field(contact,"draft");
        if(!draft.isEmpty()){
            MaterialButton copy=new MaterialButton(this);
            copy.setText("Sao chép nội dung");
            copy.setOnClickListener(v->{
                getSystemService(android.content.ClipboardManager.class)
                    .setPrimaryClip(android.content.ClipData.newPlainText("TK Sport",draft));
                Toast.makeText(this,"Đã sao chép nội dung liên hệ sân.",Toast.LENGTH_SHORT).show();
            });
            box.addView(copy,-1,-2);
        }
        JSONArray links=contact.optJSONArray("links");
        if(links==null)return;
        for(int i=0;i<links.length();i++){
            JSONObject link=links.optJSONObject(i);
            if(link==null)continue;
            String url=field(link,"url");
            if(!url.matches("https://(zalo[.]me|m[.]me|(?:www[.])?messenger[.]com/t)/[a-zA-Z0-9._-]+/?"))continue;
            MaterialButton open=new MaterialButton(this);
            open.setText(field(link,"label"));
            open.setOnClickListener(v->{
                try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));}
                catch(android.content.ActivityNotFoundException e){notice.setText("Không mở được liên kết liên hệ.");}
            });
            box.addView(open,-1,-2);
        }
    }

    private void renderMessages(JSONArray rows){
        if(displayed.equals(rows.toString()))return;
        boolean follow=displayed.isEmpty()||!scroll.canScrollVertically(1);
        displayed=rows.toString();
        history.removeAllViews();
        if(rows.length()==0)bubble(false,"Hỗ trợ TK Sport","Gửi tin nhắn hoặc chọn loại sự cố bên dưới. Bạn có thể đính kèm một ảnh.");
        SimpleDateFormat fmt=new SimpleDateFormat("dd/MM HH:mm",Locale.ROOT);
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            if(row==null)continue;
            boolean staff=row.optBoolean("isStaff");
            String stamp=fmt.format(new Date(time(field(row,"createdAt"))));
            LinearLayout box=bubble(!staff,(staff?"Nhân viên · ":"")+field(row,"sender")+" · "+stamp,field(row,"content"));
            if(row.optBoolean("hasImage")){
                MaterialButton b=new MaterialButton(this);
                b.setText(R.string.support_attachment);
                b.setOnClickListener(v->viewImage(row.optLong("id"),b));
                box.addView(b);
            }
        }
        if(follow)bottom();
    }

    private void viewImage(long message,View button){
        button.setEnabled(false);
        AppContainer.IMAGES.execute(()->{
            Bitmap result=null;
            try{
                byte[] bytes=AppContainer.API.supportImage(ticket,message);
                BitmapFactory.Options options=new BitmapFactory.Options();
                options.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
                sample(options);
                result=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
            }catch(Exception ignored){}
            Bitmap image=result;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                button.setEnabled(true);
                if(image==null){notice.setText(R.string.support_image_error);return;}
                ImageView view=new ImageView(this);
                view.setAdjustViewBounds(true);view.setImageBitmap(image);
                new MaterialAlertDialogBuilder(this).setView(view).setPositiveButton(R.string.ui_close,null).show();
            });
        });
    }

    private void sample(BitmapFactory.Options options)throws IOException {
        if(options.outWidth<1||options.outHeight<1)throw new IOException();
        options.inJustDecodeBounds=false;
        options.inSampleSize=1;
        while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>1600)options.inSampleSize*=2;
    }
    private Object[] prepare(Uri uri)throws IOException {
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,options);}
        sample(options);
        Bitmap image;
        try(InputStream in=getContentResolver().openInputStream(uri)){image=BitmapFactory.decodeStream(in,null,options);}
        if(image==null)throw new IOException();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        for(int quality:new int[]{88,75,60}){
            out.reset();
            if(image.compress(Bitmap.CompressFormat.JPEG,quality,out)&&out.size()<=2097152)
                return new Object[]{Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP),image};
        }
        throw new IOException();
    }
    private void preview(){
        ImageView view=findViewById(R.id.support_preview);
        Bitmap photo=(Bitmap)model.cache.get("preview");
        view.setImageBitmap(photo);
        view.setVisibility(photo==null?View.GONE:View.VISIBLE);
        attach.setText(photo==null?R.string.support_attach:R.string.support_detach);
    }
    private void clearPhoto(){model.cache.remove("photo");model.cache.remove("preview");preview();}
}
