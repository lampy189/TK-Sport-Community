package com.tksport.app.presentation.home;

import android.content.Intent;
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
import com.tksport.app.R;
import com.tksport.app.presentation.common.PanelStyle;
import com.tksport.app.data.repository.*;
import com.tksport.app.data.repository.ShopRepository.*;
import com.tksport.app.di.AppContainer;
import com.tksport.app.domain.model.ApiModels.*;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.common.*;
import org.json.*;
import java.util.*;
import java.text.*;
import static com.tksport.app.domain.model.TicketRules.*;

public final class ShopActivity extends AppCompatActivity {
    private final ShopRepository repo=new ShopRepository(AppContainer.API);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private RequestViewModel model;
    private ProductImageLoader images;
    private LocalCart cart;
    private Catalog catalog;
    private LinearLayout page;
    private TextView notice;
    private String mode;
    private long id;
    private int quantity=1,filter;
    private boolean busy,started,active,poll;
    private long expires;
    private TextView timer;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        setContentView(R.layout.activity_tickets);
        EdgeInsets.apply(this,R.id.ticket_root);
        mode=getIntent().getStringExtra("mode");
        id=getIntent().getLongExtra("id",0);
        if(saved!=null){quantity=saved.getInt("quantity",1);filter=saved.getInt("filter",0);}
        MaterialToolbar bar=findViewById(R.id.ticket_toolbar);
        bar.setTitle("product".equals(mode)?getString(R.string.store_detail):"cart".equals(mode)?getString(R.string.api_cart):
                "orders".equals(mode)?"Đơn hàng của tôi":"invoice".equals(mode)?"Hóa đơn":"Chi tiết đơn hàng");
        bar.setNavigationOnClickListener(v->finish());
        page=findViewById(R.id.ticket_content);
        notice=findViewById(R.id.ticket_notice);
        model=new ViewModelProvider(this,new RequestViewModel.Factory(AppContainer.REPOSITORY,AppContainer.IO)).get(RequestViewModel.class);
        images=new ProductImageLoader(model.repository,AppContainer.IMAGES);
        findViewById(R.id.ticket_refresh).setOnClickListener(v->load(poll));
        model.state.observe(this,this::receive);
        if(model.state.getValue()==null)load(false);
    }

    private void launch(String next,long target) {
        startActivity(new Intent(this,ShopActivity.class).putExtra("mode",next).putExtra("id",target));
    }

    private void load(boolean refresh) {
        if(busy)return;
        switch(mode){
            case "product":case "cart":model.run("catalog",repo::catalog);break;
            case "orders":model.run("orders",repo::orders);break;
            case "invoice":request(Op.INVOICE);break;
            default:request(refresh?Op.REFRESH:Op.READ);
        }
    }

    private void request(Op op){model.run(op.name(),()->repo.order(id,op));}

    private void receive(RequestViewModel.State s) {
        if(s==null)return;
        busy=s.busy;
        findViewById(R.id.ticket_refresh).setEnabled(!busy);
        findViewById(R.id.ticket_progress).setVisibility(busy?View.VISIBLE:View.INVISIBLE);
        if(busy)return;
        if(s.unauthorized){
            startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();return;
        }
        poll=false;timer=null;
        page.removeAllViews();
        notice.setText(s.error==null?"":s.error);
        if(s.error!=null){
            if("create".equals(s.action)) {
                line(page,getString(R.string.api_request_failed),false);
                button(page,"Kiểm tra đơn đã tạo",()->launch("orders",0));
            }
            if("order".equals(mode)) {
                line(page,"Chưa xác minh được trạng thái mới nhất. Nếu đã chuyển tiền, đừng thanh toán lại.",false);
                button(page,"Kiểm tra giao dịch",()->request(Op.REFRESH));
            }
            return;
        }
        switch(s.action){
            case "catalog":
                catalog=(Catalog)s.value;
                cart=new LocalCart(this,catalog.scope);
                if("product".equals(mode))product();else basket();
                break;
            case "orders":orders((JSONArray)s.value);break;
            case "create":
                model.consume();
                launch("order",((Payment)s.value).id);
                finish();break;
            case "CANCEL":case "RECEIVE":
                Toast.makeText(this,"CANCEL".equals(s.action)?"Đã hủy đơn":"Đã xác nhận nhận hàng",Toast.LENGTH_SHORT).show();
                load(false);break;
            case "INVOICE":invoice((JSONObject)s.value);break;
            default:order((JSONObject)s.value);
        }
        schedule();
    }

    private final Runnable refreshTask=()->load(true);
    private void schedule(){
        handler.removeCallbacks(refreshTask);
        if(active&&poll)handler.postDelayed(refreshTask,15000);
    }

    private final Runnable tick=new Runnable(){
        @Override public void run(){
            if(timer!=null) {
                long remaining=Math.max(0,(expires-System.currentTimeMillis()+999)/1000);
                timer.setText(String.format(Locale.ROOT,"Còn %02d:%02d để thanh toán",remaining/60,remaining%60));
                if(remaining==0){
                    timer=null;page.removeAllViews();
                    if(!busy)load(true);
                }
            }
            handler.postDelayed(this,1000);
        }
    };
    @Override protected void onResume(){
        super.onResume();
        active=true;
        if(started)load(poll);
        started=true;schedule();handler.post(tick);
    }
    @Override protected void onPause(){
        active=false;handler.removeCallbacksAndMessages(null);super.onPause();
    }
    @Override protected void onDestroy(){images.close();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle out){
        out.putInt("quantity",quantity);out.putInt("filter",filter);super.onSaveInstanceState(out);
    }

    private String money(long n){return NumberFormat.getIntegerInstance(new Locale("vi","VN")).format(n)+" đ";}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout card(){
        MaterialCardView view=new MaterialCardView(this);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.bottomMargin=dp(12);page.addView(view,params);
        LinearLayout box=new LinearLayout(this);
        box.setPadding(dp(14),dp(12),dp(14),dp(12));
        box.setOrientation(LinearLayout.VERTICAL);
        view.addView(box,-1,-2);
        return box;
    }

    private TextView line(LinearLayout parent,String text,boolean title){
        TextView v=new TextView(this);
        v.setTextAppearance(title?R.style.TextAppearance_TKSport_Title:R.style.TextAppearance_TKSport_Body);
        if(title && text.endsWith(" đ")) v.setTextColor(getColor(R.color.tk_primary));
        v.setText(text);v.setPadding(0,dp(4),0,dp(4));if(title && parent.getChildCount()==0) PanelStyle.heading(v,R.drawable.ic_nav_shop);
        parent.addView(v);
        return v;
    }

    private MaterialButton button(LinearLayout parent,String text,Runnable task){
        MaterialButton b=new MaterialButton(this);
        b.setText(text);
        b.setOnClickListener(v->{if(!busy)task.run();});
        parent.addView(b,-1,-2);
        return b;
    }

    private void photo(LinearLayout parent,Card item,int size){
        ImageView image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        parent.addView(image,-1,dp(size));
        images.load(item.id,item.title,image);
    }

    private void confirm(String title,String message,Runnable submit){
        new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(message)
                .setNegativeButton(R.string.api_cancel,null)
                .setPositiveButton(R.string.api_confirm,(d,w)->{if(!busy)submit.run();}).show();
    }

    private void product(){
        Card item=catalog.products.get(id);
        if(item==null){line(page,"Sản phẩm không còn được bán tại cơ sở này.",false);return;}
        LinearLayout box=card();
        photo(box,item,200);
        line(box,item.title,true);
        line(box,item.detail+" · "+item.status,false);
        line(box,money(item.price),true);
        line(box,"Tồn kho "+item.available+" · Đã có trong giỏ "+cart.count(id),false);
        int available=Math.min(Short.MAX_VALUE,item.available)-cart.count(id);
        if(available>0){
            NumberPicker picker=new NumberPicker(this);
            picker.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
            picker.setMinValue(1);picker.setMaxValue(available);picker.setWrapSelectorWheel(false);
            quantity=Math.min(quantity,available);
            picker.setValue(quantity);
            line(box,getString(R.string.store_quantity),false);
            box.addView(picker,-1,dp(126));
            TextView amount=line(box,money(quantity*item.price),true);
            picker.setOnValueChangedListener((p,old,n)->{quantity=n;amount.setText(money(n*item.price));});
            button(page,"Thêm vào giỏ",()->{
                cart.set(id,cart.count(id)+picker.getValue());
                Toast.makeText(this,R.string.api_added,Toast.LENGTH_SHORT).show();
                quantity=1;page.removeAllViews();product();
            });
            button(page,"Thêm và xem giỏ hàng",()->{
                cart.set(id,cart.count(id)+picker.getValue());launch("cart",0);
            });
        }else line(box,item.available==0?"Hết hàng":"Đã đạt số lượng tối đa.",false);
        if(!cart.snapshot().isEmpty())button(page,"Xem giỏ hàng",()->launch("cart",0));
    }

    private void basket(){
        page.removeAllViews();
        Map<Long,Integer> snapshot=cart.snapshot();
        if(snapshot.isEmpty()){line(page,getString(R.string.api_cart_empty),true);button(page,"Tiếp tục mua sắm",this::finish);return;}
        for(Map.Entry<Long,Integer> entry:snapshot.entrySet()){
            long product=entry.getKey();
            int n=entry.getValue();
            Card item=catalog.products.get(product);
            LinearLayout box=card();
            if(item==null)line(box,"Sản phẩm #"+product+" đã ngừng bán",true);
            else{
                photo(box,item,84);
                line(box,item.title,true);
                line(box,n+" × "+money(item.price)+" = "+money(n*item.price),false);
                if(n>item.available)line(box,"Chỉ còn "+item.available+" sản phẩm.",false);
                LinearLayout row=new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                box.addView(row,-1,-2);
                MaterialButton minus=button(row,"−",()->{cart.set(product,n-1);basket();});
                minus.setEnabled(n>1);
                minus.setContentDescription("Giảm số lượng "+item.title);
                minus.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
                TextView count=line(row,String.valueOf(n),true);
                count.setGravity(Gravity.CENTER);
                count.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
                MaterialButton plus=button(row,"+",()->{cart.set(product,n+1);basket();});
                plus.setContentDescription("Tăng số lượng "+item.title);
                plus.setEnabled(n<Math.min(item.available,Short.MAX_VALUE));
                plus.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
            }
            button(box,"Xóa khỏi giỏ",()->{cart.set(product,0);basket();});
        }
        long total;
        try{total=ShopRepository.total(catalog,snapshot);}
        catch(IllegalArgumentException invalid){line(page,invalid.getMessage(),false);return;}
        line(page,"Tổng cộng · "+money(total),true);
        String key=cart.key();
        Catalog original=catalog;
        LocalCart source=cart;
        line(page,getString(R.string.api_price_change),false);
        button(page,getString(R.string.api_checkout),()->confirm("Xác nhận đặt hàng",
                snapshot.size()+" loại sản phẩm · "+money(total)+"\nTạo đơn chờ thanh toán tại cơ sở hiện tại?",()->
                model.run("create",()->{
                    if(!source.current(key))throw new IllegalStateException("Giỏ hàng đã thay đổi, hãy tải lại.");
                    ShopRepository.validate(original,repo.catalog(),snapshot);
                    Payment result=model.repository.createCart(snapshot,key);
                    source.completed(key);
                    return result;
                })));
    }

    private String label(JSONObject o){
        switch(ShopRepository.state(o)){
            case "Cancelled":return "Đã hủy";
            case "Expired":return "Đã hết hạn";
            case "Failed":return "Thanh toán thất bại";
            case "NeedsReview":return "Cần đối soát";
            case "Delivered":return "Đã giao · Chờ xác nhận";
            case "Received":return "Đã nhận hàng";
            case "Paid":return "Đã thanh toán · Chờ giao";
            default:return "Chờ thanh toán";
        }
    }

    private int group(JSONObject o){
        switch(ShopRepository.state(o)){
            case "Pending":return 1;
            case "Paid":return 2;
            case "Delivered":return 3;
            case "Received":return 4;
            default:return 5;
        }
    }

    private void orders(JSONArray all){
        page.removeAllViews();
        Spinner spinner=new Spinner(this);
        String[] groups={"Tất cả đơn hàng","Chờ thanh toán","Chờ giao","Chờ xác nhận","Đã nhận","Đã hủy và khác"};
        spinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,groups));
        spinner.setSelection(filter);
        page.addView(spinner,-1,dp(52));
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> v){}
            public void onItemSelected(AdapterView<?> v,View item,int pos,long key){
                if(v.getParent()!=null&&pos!=filter){filter=pos;orders(all);}
            }
        });
        for(int i=0;i<all.length();i++){
            JSONObject o=all.optJSONObject(i);
            if(o==null||filter!=0&&group(o)!=filter)continue;
            LinearLayout box=card();
            line(box,field(o,"orderCode"),true);
            line(box,label(o),false);
            JSONArray lines=o.optJSONArray("lines");
            if(lines!=null&&lines.length()>0)line(box,field(lines.optJSONObject(0),"name")+
                    (lines.length()>1?" và "+(lines.length()-1)+" mặt hàng khác":""),false);
            line(box,money(o.optLong("totalAmount")),true);
            button(box,"Chi tiết đơn",()->launch("order",o.optLong("id")));
        }
        if(page.getChildCount()==1)line(page,"Chưa có đơn hàng trong mục này.",false);
    }

    private void lines(JSONObject obj){
        LinearLayout box=card();
        JSONArray rows=obj.optJSONArray("lines");
        if(rows!=null)for(int i=0;i<rows.length();i++){
            JSONObject item=rows.optJSONObject(i);
            if(item==null)continue;
            line(box,field(item,"name"),true);
            line(box,item.optInt("quantity")+" × "+money(item.optLong("unitPriceVnd"))+" = "+money(item.optLong("subtotalVnd")),false);
        }
        line(box,"Tổng cộng · "+money(obj.optLong("totalAmount")),true);
    }

    private void invoice(JSONObject data){
        LinearLayout box=card();
        line(box,field(data,"code"),true);
        line(box,"Đơn "+field(data,"orderCode"),false);
        long issued=time(field(data,"issuedAt"));
        SimpleDateFormat fmt=new SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.ROOT);
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        if(issued>0)line(box,"Ngày xuất "+fmt.format(new Date(issued)),false);
        line(box,"Khách hàng "+field(data,"customerName"),false);
        line(box,field(data,"method")+" · "+field(data,"paymentReference"),false);
        lines(data);
    }

    private void order(JSONObject data){
        LinearLayout box=card();
        line(box,field(data,"orderCode"),true);
        line(box,label(data),false);
        if(!field(data,"referenceCode").isEmpty())line(box,"Mã giao dịch "+field(data,"referenceCode"),false);
        lines(data);
        String state=ShopRepository.state(data);
        if("Pending".equals(state)){
            String url=field(data,"checkoutUrl");
            expires=time(field(data,"expiresAt"));
            poll="payos".equalsIgnoreCase(field(data,"paymentMethod"))&&"Pending".equals(field(data,"paymentState"));
            if(expires>0 && expires<=System.currentTimeMillis()){
                line(page,"Đã hết thời gian thanh toán. Kiểm tra giao dịch trước khi đặt đơn khác.",false);
            }else if(url.isEmpty()||expires==0){
                button(page,"Thanh toán với payOS",()->request(Op.PAY));
            } else {
                Uri uri=Uri.parse(url);
                if("https".equalsIgnoreCase(uri.getScheme())&&uri.getHost()!=null&&uri.getUserInfo()==null){
                    poll=true;
                    timer=line(page,"Đang chờ thanh toán",true);
                    line(page,"Quét QR bằng camera để mở trang thanh toán payOS.",false);
                    ImageView image=new ImageView(this);
                    image.setContentDescription("QR thanh toán đơn hàng");
                    page.addView(image,-1,dp(216));
                    AppContainer.IMAGES.execute(()->{
                        try{
                            var qr=TicketActivity.encodeQr(url);
                            runOnUiThread(()->image.setImageBitmap(qr));
                        }catch(Exception invalid){runOnUiThread(()->image.setVisibility(View.GONE));}
                    });
                    button(page,getString(R.string.api_pay),()->{
                        if(System.currentTimeMillis()>=expires){load(true);return;}
                        try{startActivity(new Intent(Intent.ACTION_VIEW,uri).addCategory(Intent.CATEGORY_BROWSABLE));}
                        catch(android.content.ActivityNotFoundException e){notice.setText(R.string.ticket_browser_missing);}
                    });
                }else line(page,"Liên kết thanh toán không hợp lệ.",false);
            }
            if(poll)button(page,"Kiểm tra chuyển khoản",()->request(Op.REFRESH));
        }
        if(data.optBoolean("canCancel"))button(page,"Hủy đơn",()->confirm("Hủy đơn "+field(data,"orderCode"),
                "Hàng đang giữ sẽ được trả lại kho. Nếu đã chuyển khoản, hãy kiểm tra thanh toán trước.",()->request(Op.CANCEL)));
        if("NeedsReview".equals(state))line(page,"Đơn đang được đối soát. Vui lòng không chuyển tiền thêm.",false);
        if("Delivered".equals(state))button(page,"Xác nhận đã nhận hàng",()->confirm("Xác nhận nhận hàng",
                "Bạn đã nhận đủ các sản phẩm trong đơn "+field(data,"orderCode")+"?",()->request(Op.RECEIVE)));
        if(!data.isNull("invoice"))button(page,"Xem hóa đơn",()->launch("invoice",id));
        JSONArray history=data.optJSONArray("history");
        if(history!=null&&history.length()>0){
            line(page,"Lịch sử đơn hàng",true);
            for(int i=0;i<history.length();i++)line(page,field(history.optJSONObject(i),"label"),false);
        }
    }
}
