package com.tksport.app.presentation.home;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.widget.NestedScrollView;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.tksport.app.R;
import com.tksport.app.presentation.common.PanelStyle;
import com.tksport.app.di.AppContainer;
import com.tksport.app.domain.model.ApiModels.*;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.common.*;
import java.text.NumberFormat;
import java.util.*;

public class MainActivity extends AppCompatActivity {
    private RequestViewModel model;
    private Home data;
    private NotificationPanel notices;
    private PushSettings push;
    private com.tksport.app.presentation.profile.ProfilePanel profilePanel;
    private ProductImageLoader images;
    private int selectedTab=R.id.nav_home;
    private boolean pickleball,busy;
    private BottomNavigationView navigation;
    private int sessionLimit = 10;
    private SessionFilters filters;
    private androidx.activity.result.ActivityResultLauncher<Intent> booking;

    private void openBooking(long session) {
        if(!busy) booking.launch(new Intent(this,BookingActivity.class).putExtra("session",session).putExtra("pickle",pickleball));
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);WindowCompat.enableEdgeToEdge(getWindow());setContentView(R.layout.activity_main);EdgeInsets.apply(this,R.id.main);
        model=new ViewModelProvider(this,new RequestViewModel.Factory(AppContainer.REPOSITORY,AppContainer.IO)).get(RequestViewModel.class);
        profilePanel = new com.tksport.app.presentation.profile.ProfilePanel(this, model);
        images=new ProductImageLoader(model.repository,AppContainer.IMAGES);
        if(saved!=null){
            selectedTab=saved.getInt("tab",R.id.nav_home);pickleball=saved.getBoolean("sport");}
        ((TextView)findViewById(R.id.home_center)).setText(R.string.app_name);
        booking=registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),result->{
            Intent order=result.getData();
            if(result.getResultCode()==RESULT_OK && order!=null) {
                booking.launch(new Intent(this,TicketActivity.class).putExtra("order",order.getLongExtra("order",0)));
            } else if(data!=null) reload();
        });
        push=new PushSettings(this);
        findViewById(R.id.open_week).setOnClickListener(v->booking.launch(new Intent(this,ScheduleActivity.class)));
        findViewById(R.id.open_late).setOnClickListener(v->booking.launch(new Intent(this,ScheduleActivity.class).putExtra("late",true)));
        findViewById(R.id.open_delivery).setOnClickListener(v->booking.launch(new Intent(this,DeliveryActivity.class)));
        findViewById(R.id.chat_shortcut).setOnClickListener(v->quickChat());
        findViewById(R.id.open_ai).setOnClickListener(v->booking.launch(new Intent(this,SupportActivity.class)));
        notices=new NotificationPanel(this,next->booking.launch(next),this::backToLogin);
        findViewById(R.id.profile_friends).setOnClickListener(v->booking.launch(CommunityActivity.intent(this,"friends",0,"")));
        findViewById(R.id.open_community).setOnClickListener(v->booking.launch(CommunityActivity.intent(this,"members",0,"")));
        findViewById(R.id.open_invitations).setOnClickListener(v->booking.launch(CommunityActivity.intent(this,"invitations",0,"")));
        filters=new SessionFilters(this,(String[])model.cache.computeIfAbsent("filters",key->new String[4]),()->{sessionLimit=10;renderSessions();});
        findViewById(R.id.filters).setOnClickListener(v->{if(data!=null)filters.show(data.sessions,pickleball);});
        ((HomeScrollView)findViewById(R.id.home_scroll)).setRefresh(()->{
            if(!busy && (selectedTab==R.id.nav_home||selectedTab==R.id.nav_sessions||selectedTab==R.id.nav_shop)) reload();
        });
        findViewById(R.id.home_center).setOnClickListener(v->{
            if(!busy && selectedTab!=R.id.nav_profile) findViewById(R.id.change_center).performClick();
        });
        findViewById(R.id.quick_court).setOnClickListener(v->openBooking(0));
        findViewById(R.id.session_court).setOnClickListener(v->openBooking(0));
        findViewById(R.id.next_ticket).setOnClickListener(v->findViewById(R.id.my_tickets).performClick());
        navigation=findViewById(R.id.bottom_navigation);navigation.setOnItemSelectedListener(item->{showTab(item.getItemId());return true;});navigation.setSelectedItemId(selectedTab);
        ChipGroup filter=findViewById(R.id.sport_filter);filter.check(pickleball?R.id.filter_pickleball:R.id.filter_badminton);filter.setOnCheckedStateChangeListener((g,ids)->{sessionLimit=10;pickleball=ids.contains(R.id.filter_pickleball);filters.clear();});
        findViewById(R.id.browse_sessions).setOnClickListener(v->navigation.setSelectedItemId(R.id.nav_sessions));
        for(int id:new int[]{R.id.view_cart,R.id.shop_cart})findViewById(id).setOnClickListener(v->shop("cart",0));
        findViewById(R.id.shop_orders).setOnClickListener(v->shop("orders",0));
        EditText search=findViewById(R.id.store_search);
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable s){renderProducts();}
        });
        Spinner category=findViewById(R.id.store_category);
        category.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> parent){}
            public void onItemSelected(AdapterView<?> parent,View view,int i,long id){renderProducts();}
        });
        findViewById(R.id.reload_api).setOnClickListener(v->{if(selectedTab==R.id.nav_profile && data!=null)profilePanel.refresh();else reload();});
        var skills = registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
                result -> { if(result.getResultCode()==RESULT_OK) profilePanel.refresh(); });
        findViewById(R.id.open_skills).setOnClickListener(v -> {
            if(!busy) skills.launch(new Intent(this,com.tksport.app.presentation.profile.SkillActivity.class));
        });
        findViewById(R.id.change_center).setOnClickListener(v -> model.run("chooseCenter",model.repository::centers));
        findViewById(R.id.my_orders).setOnClickListener(v->shop("orders",0));
        findViewById(R.id.my_tickets).setOnClickListener(v->{ if(!busy) booking.launch(new Intent(this,TicketActivity.class)); });
        findViewById(R.id.return_login).setOnClickListener(v->new MaterialAlertDialogBuilder(this).setMessage(R.string.api_signout_confirm).setNegativeButton(R.string.api_cancel,null).setPositiveButton(R.string.api_confirm,(d,w)->model.run("logout",()->{SportMessagingService.signOut(getApplicationContext());model.repository.logout();return true;})).show());
        model.state.observe(this,s->{if(s==null)return;busy=s.busy;profilePanel.setBusy(busy);findViewById(R.id.home_progress).setVisibility(busy?View.VISIBLE:View.INVISIBLE);findViewById(R.id.reload_api).setEnabled(!busy);visible(R.id.api_status,!busy&&s.error!=null);
            ((TextView)findViewById(R.id.api_status)).setText(s.error);
            if(busy)return;
            if(s.unauthorized||s.action.equals("logout")){model.consume();backToLogin();return;}
            if(s.error!=null){model.consume();return;}
            if ("chooseCenter".equals(s.action)) {
                model.consume();
                chooseCenter((List<Center>)s.value);
                return;
            }
            if ("switchCenter".equals(s.action)) {
                model.consume();
                if(Boolean.TRUE.equals(s.value)) {
                    model.cache.clear();
                    startActivity(new Intent(this,MainActivity.class));
                    finish();
                } else reload();
                return;
            }
            if ("saveProfile".equals(s.action) || "loadProfile".equals(s.action)) {
                Profile updated = (Profile)s.value;
                if (data != null) {
                    data = new Home(data.sessions,data.products,data.notifications,updated,data.centerName,data.upcoming,data.failures);
                    model.cache.put("home",data);
                }
                profilePanel.bind(updated, true);
                if ("saveProfile".equals(s.action)) Snackbar.make(findViewById(R.id.main),R.string.profile_saved,Snackbar.LENGTH_SHORT).show();
                model.consume();
                return;
            }
            
            if(s.action.equals("home")){
                data=(Home)s.value;render();
                push.signedIn();
                if(getIntent().getBooleanExtra("push",false)){
                    getIntent().removeExtra("push");
                    navigation.setSelectedItemId(R.id.nav_notifications);
                }
            }
            
            model.consume();
        });
        if(model.cache.containsKey("home")){data=(Home)model.cache.get("home");render();}else reload();
    }
    private void quickChat(){
        var sheet=new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        ScrollView scroll=new ScrollView(this);
        LinearLayout box=new LinearLayout(this);
        int gap=getResources().getDimensionPixelSize(R.dimen.tk_space_md);
        box.setPadding(gap,gap,gap,gap);
        box.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(box);
        sheet.setContentView(scroll);
        TextView title=new TextView(this);
        title.setTextAppearance(R.style.TextAppearance_TKSport_Title);
        title.setText("Đang tải bạn bè…");
        box.addView(title);
        sheet.show();
        AppContainer.IO.execute(()->{
            try{
                var rows=new com.tksport.app.data.repository.CommunityRepository(AppContainer.API).friends();
                runOnUiThread(()->{
                    if(!sheet.isShowing()||isDestroyed())return;
                    title.setText(rows.length()==0?"Chưa có bạn bè":"Nhắn tin nhanh");
                    for(int i=0;i<rows.length();i++){
                        var item=rows.optJSONObject(i);
                        if(item==null||item.optLong("friendPlayerId")<=0)continue;
                        String name=item.optString("fullName");
                        int count=item.optInt("unreadCount");
                        var link=new com.google.android.material.button.MaterialButton(this);
                        link.setText(name+(count>0?" · "+count+" chưa đọc":""));
                        link.setIconResource(R.drawable.ic_chat);
                        link.setOnClickListener(v->{
                            sheet.dismiss();
                            booking.launch(CommunityActivity.intent(this,"chat",item.optLong("friendPlayerId"),name));
                        });
                        box.addView(link,-1,-2);
                    }
                });
            }catch(Exception e){runOnUiThread(()->title.setText("Chưa tải được bạn bè. Hãy thử lại."));}
        });
    }

    private void chooseCenter(List<Center> centers) {
        List<Center> options=new ArrayList<>();
        for(Center center:centers) if(data==null || !center.name.equals(data.centerName)) options.add(center);
        String[] names=new String[options.size()];
        for(int i=0;i<names.length;i++) names[i]=options.get(i).name;
        if(names.length==0) {
            Snackbar.make(findViewById(R.id.main),R.string.api_empty,Snackbar.LENGTH_SHORT).show();
            return;
        }
        new MaterialAlertDialogBuilder(this).setTitle(R.string.change_center).setItems(names,(dialog,index)->{
            Center target=options.get(index);
            new MaterialAlertDialogBuilder(this).setMessage(getString(R.string.switch_confirm,target.name))
                    .setNegativeButton(R.string.api_cancel,null)
                    .setPositiveButton(R.string.api_confirm,(d,w)->model.run("switchCenter",()->model.repository.selectCenter(target.id))).show();
        }).setNegativeButton(R.string.api_cancel,null).show();
    }

    private void reload(){model.run("home",()->model.repository.home());}
    private void backToLogin(){startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));finish();}
    private void showTab(int tab){selectedTab=tab;profilePanel.setVisible(tab==R.id.nav_profile);sessionLimit=10;renderSessions();boolean home=tab==R.id.nav_home;findViewById(R.id.home_center).setClickable(tab!=R.id.nav_profile);visible(R.id.home_center,home||tab==R.id.nav_sessions||tab==R.id.nav_shop);visible(R.id.home_intro,home);visible(R.id.welcome_name,home);visible(R.id.session_filters,tab==R.id.nav_sessions);visible(R.id.sport_filter,home||tab==R.id.nav_sessions);visible(R.id.session_section,home||tab==R.id.nav_sessions);visible(R.id.shop_section,home||tab==R.id.nav_shop);visible(R.id.shop_heading,home);visible(R.id.store_tools,tab==R.id.nav_shop);visible(R.id.view_cart,false);renderProducts();visible(R.id.notification_section,tab==R.id.nav_notifications);visible(R.id.profile_section,tab==R.id.nav_profile);((MaterialToolbar)findViewById(R.id.home_toolbar)).setTitle(tab==R.id.nav_sessions?R.string.nav_sessions:tab==R.id.nav_shop?R.string.nav_shop:tab==R.id.nav_notifications?R.string.nav_notifications:tab==R.id.nav_profile?R.string.nav_profile:R.string.nav_home);((NestedScrollView)findViewById(R.id.home_scroll)).scrollTo(0,0);}
    private void visible(int id,boolean show){findViewById(id).setVisibility(show?View.VISIBLE:View.GONE);}
    private void render(){
        ((TextView)findViewById(R.id.welcome_name)).setText(getString(R.string.home_hello,data.profile.name));
        ((TextView)findViewById(R.id.next_ticket)).setText(data.upcoming.isEmpty()?getString(R.string.no_schedule):data.upcoming);
        ((TextView)findViewById(R.id.home_center)).setText(data.centerName);renderSessions();
        Spinner category=findViewById(R.id.store_category);
        String previous=(String)category.getSelectedItem();
        TreeSet<String> names=new TreeSet<>();
        for(Card product:data.products) if(!product.detail.isEmpty()) names.add(product.detail);
        List<String> options=new ArrayList<>(names);
        options.add(0,getString(R.string.store_all));
        category.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,options));
        category.setSelection(Math.max(0,options.indexOf(previous)));
        renderProducts();if(data.notifications!=null)notices.apply(data.notifications);profilePanel.bind(data.profile,false);}
    private void empty(LinearLayout list){if(list.getChildCount()==0){TextView text=new TextView(this);String section=list.getId()==R.id.session_list?"sessions":list.getId()==R.id.product_list?"products":"notifications";
            if(data.failures.contains(section)) {
                com.google.android.material.button.MaterialButton retry=new com.google.android.material.button.MaterialButton(this);
                retry.setText(R.string.section_retry);
                retry.setOnClickListener(v->reload());
                list.addView(retry);
            } else {PanelStyle.empty(text,R.drawable.ic_search);text.setText(R.string.api_empty);list.addView(text);}}}
    private String money(long value){return NumberFormat.getIntegerInstance(new Locale("vi","VN")).format(value)+" đ";}
    private void label(View root,int id,String value){((TextView)root.findViewById(id)).setText(value);}
    private void renderSessions(){LinearLayout list=findViewById(R.id.session_list);list.removeAllViews();if(data==null)return;
        List<Card> displayed=new ArrayList<>(data.sessions);
        displayed.sort(Comparator.comparing((Card c)->!c.open()).thenComparing(c->selectedTab==R.id.nav_home&&!c.slot.reason.isEmpty())
                .thenComparing(c->c.slot.day+c.slot.start));
        for(Card c:displayed){
            if(selectedTab==R.id.nav_sessions&&!filters.matches(c))continue;
            if(c.sport.toLowerCase(Locale.ROOT).contains("pickle")!=pickleball)continue;
            if (list.getChildCount() >= (selectedTab == R.id.nav_home ? 2 : sessionLimit)) {
                com.google.android.material.button.MaterialButton more = new com.google.android.material.button.MaterialButton(this);
                more.setText(selectedTab == R.id.nav_home ? R.string.home_more : R.string.booking_more);
                more.setOnClickListener(v -> {
                    if (selectedTab == R.id.nav_home) navigation.setSelectedItemId(R.id.nav_sessions);
                    else { sessionLimit += 10; renderSessions(); }
                });
                list.addView(more);
                break;
            }
            View card=getLayoutInflater().inflate(R.layout.item_session_card,list,false);label(card,R.id.session_title,c.title);label(card,R.id.session_meta,c.detail);String status=c.available<=0?"Đã đầy":c.open()?"Còn "+c.available+" chỗ":"Đã đóng";
            label(card,R.id.session_status,status+(c.slot.band.isEmpty()?"":" · "+c.slot.band));
            if(!c.open() || c.available<=0) {
                TextView state=card.findViewById(R.id.session_status);
                state.setBackgroundResource(R.drawable.bg_field);
                state.setTextColor(getColor(R.color.tk_muted));
            }
            if(pickleball)((ImageView)card.findViewById(R.id.session_image)).setImageResource(R.drawable.illustration_racket);label(card,R.id.session_price,money(c.price));
            ((TextView)card.findViewById(R.id.session_join)).setText(R.string.ui_secondary);
            card.findViewById(R.id.session_join).setOnClickListener(v ->
                openBooking(c.id));
            list.addView(card);
        }empty(list);
    }
    private void shop(String mode,long product) {
        if(!busy)booking.launch(new Intent(this,ShopActivity.class).putExtra("mode",mode).putExtra("id",product));
    }

    private void renderProducts(){
        if(data==null)return;
        LinearLayout list=findViewById(R.id.product_list);
        list.removeAllViews();
        Spinner category=findViewById(R.id.store_category);
        String query=((EditText)findViewById(R.id.store_search)).getText().toString().trim().toLowerCase(Locale.ROOT);
        LinearLayout row=null;
        int count=0;
        int pad=(int)(getResources().getDisplayMetrics().density*8);
        for(Card product:data.products) {
            if(selectedTab==R.id.nav_shop) {
                if(category.getSelectedItemPosition()>0&&!product.detail.equals(category.getSelectedItem()))continue;
                if(!(product.title+" "+product.status).toLowerCase(Locale.ROOT).contains(query))continue;
            } else if(count==4) break;
            if(count++%2==0) {
                row=new LinearLayout(this);
                list.addView(row,-1,-2);
            }
            var card=new com.google.android.material.card.MaterialCardView(this);
            var box=new LinearLayout.LayoutParams(0,-1,1);
            box.setMargins(pad/2,pad/2,pad/2,pad/2);
            row.addView(card,box);
            card.setOnClickListener(v->shop("product",product.id));
            LinearLayout body=new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(pad,pad,pad,pad);
            card.addView(body,-1,-2);
            ImageView image=new ImageView(this);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setBackgroundResource(R.drawable.bg_mint);
            image.setClipToOutline(true);
            body.addView(image,-1,pad*10);
            images.load(product.id,product.title,image);
            for(String text:new String[]{product.title,money(product.price),product.available>0?"Còn "+product.available:"Hết hàng"}) {
                TextView line=new TextView(this);
                line.setTextAppearance(text.equals(product.title)?R.style.TextAppearance_TKSport_Body:R.style.TextAppearance_TKSport_Caption);
                line.setText(text);
                if(text.equals(product.title)){line.setPadding(0,pad,0,0);line.setMinLines(2);line.setMaxLines(2);line.setEllipsize(android.text.TextUtils.TruncateAt.END);}
                else if(text.equals(money(product.price))) {
                    line.setTextAppearance(R.style.TextAppearance_TKSport_Title);
                    line.setTextColor(getColor(R.color.tk_primary));
                    line.setPadding(0,pad/2,0,pad/2);
                } else {
                    line.setBackgroundResource(product.available>0?R.drawable.bg_mint:R.drawable.bg_field);
                    line.setTextColor(getColor(product.available>0?R.color.tk_on_primary_container:R.color.tk_error));
                    line.setPadding(pad,pad/2,pad,pad/2);
                    body.addView(line,-2,-2);
                    continue;
                }
                body.addView(line);
            }
        }
        if(selectedTab==R.id.nav_home&&data.products.size()>count){
            com.google.android.material.button.MaterialButton more=new com.google.android.material.button.MaterialButton(this);
            more.setText(R.string.home_more);
            more.setOnClickListener(v->navigation.setSelectedItemId(R.id.nav_shop));
            list.addView(more);
        }
        if(count%2==1)row.addView(new Space(this),new LinearLayout.LayoutParams(0,1,1));
        if(count==0&&!data.failures.contains("products")) {
            TextView empty=new TextView(this);PanelStyle.empty(empty,R.drawable.ic_nav_shop);empty.setText(R.string.store_empty);list.addView(empty);
        }
        empty(list);
    }

    @Override protected void onResume(){super.onResume();notices.start();}
    @Override protected void onPause(){notices.stop();super.onPause();}
    @Override protected void onDestroy(){notices.close();if(images!=null)images.close();if(profilePanel!=null)profilePanel.close();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle state){state.putInt("tab",selectedTab);state.putBoolean("sport",pickleball);super.onSaveInstanceState(state);}
}
