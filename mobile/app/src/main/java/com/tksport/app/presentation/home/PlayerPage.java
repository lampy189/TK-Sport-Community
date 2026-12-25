package com.tksport.app.presentation.home;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tksport.app.R;
import com.tksport.app.data.repository.PlayerRepository;
import com.tksport.app.di.AppContainer;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.common.*;
import java.util.concurrent.Callable;

abstract class PlayerPage extends AppCompatActivity {
    final PlayerRepository repo=new PlayerRepository(AppContainer.API);
    LinearLayout page;
    TextView notice;
    RequestViewModel model;
    boolean busy;

    boolean retainOnError(){return this instanceof GuestActivity;}
    abstract String title();
    abstract Object fetch() throws Exception;
    abstract void render(Object data);

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        setContentView(R.layout.activity_tickets);
        EdgeInsets.apply(this,R.id.ticket_root);
        MaterialToolbar bar=findViewById(R.id.ticket_toolbar);
        bar.setTitle(title());
        GuestAccess.menu(this,bar);
        bar.setNavigationOnClickListener(v->finish());
        page=findViewById(R.id.ticket_content);
        notice=findViewById(R.id.ticket_notice);
        model=new ViewModelProvider(this,new RequestViewModel.Factory(AppContainer.REPOSITORY,AppContainer.IO)).get(RequestViewModel.class);
        findViewById(R.id.ticket_refresh).setOnClickListener(v->load());
        if(GuestAccess.active(this)){
            findViewById(R.id.ticket_refresh).setVisibility(View.GONE);
            bar.getMenu().add(R.string.api_refresh).setOnMenuItemClickListener(item->{
                if(!busy)load();return true;
            });
        }
        model.state.observe(this,s->{
            if(s==null)return;
            busy=s.busy;
            findViewById(R.id.ticket_progress).setVisibility(busy?View.VISIBLE:View.INVISIBLE);
            findViewById(R.id.ticket_refresh).setEnabled(!busy);
            if(busy)return;
            if(s.unauthorized){
                startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK|Intent.FLAG_ACTIVITY_NEW_TASK));
                finish();return;
            }
            notice.setText(s.error);
            if(GuestAccess.active(this)){
                notice.setVisibility(s.error==null?View.GONE:View.VISIBLE);
                findViewById(R.id.ticket_refresh).setVisibility(s.error==null?View.GONE:View.VISIBLE);
            }
            if(s.error!=null){if(!retainOnError())page.removeAllViews();return;}
            if("change".equals(s.action)){
                Toast.makeText(this,"Đã ghi nhận yêu cầu.",Toast.LENGTH_SHORT).show();
                load();return;
            }
            page.removeAllViews();
            render(s.value);
        });
        if(model.state.getValue()==null)load();
    }

    void load(){model.run("list",this::fetch);}
    void confirm(String message,Callable<?> operation){
        new MaterialAlertDialogBuilder(this).setMessage(message).setNegativeButton(R.string.api_cancel,null)
            .setPositiveButton(R.string.api_confirm,(d,w)->model.run("change",operation)).show();
    }

    int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    LinearLayout card(){
        MaterialCardView card=new MaterialCardView(this);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.bottomMargin=dp(12);
        page.addView(card,params);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14),dp(10),dp(14),dp(10));
        card.addView(box,-1,-2);
        return box;
    }
    TextView line(LinearLayout parent,String text,int icon){
        TextView label=new TextView(this);
        label.setTextAppearance(icon==0?R.style.TextAppearance_TKSport_Body:R.style.TextAppearance_TKSport_Title);
        if(icon!=0)PanelStyle.heading(label,icon);
        label.setPadding(0,dp(5),0,dp(5));
        label.setText(text);
        parent.addView(label,-1,-2);
        return label;
    }
    MaterialButton button(LinearLayout parent,String title,Runnable task){
        MaterialButton b=new MaterialButton(this);
        b.setText(title);
        b.setOnClickListener(v->{if(!busy)task.run();});
        parent.addView(b,-1,-2);
        return b;
    }
}
