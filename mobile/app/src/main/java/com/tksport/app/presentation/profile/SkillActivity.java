package com.tksport.app.presentation.profile;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tksport.app.R;
import com.tksport.app.presentation.common.PanelStyle;
import com.tksport.app.data.repository.SkillRepository;
import com.tksport.app.data.repository.SkillRepository.*;
import com.tksport.app.di.AppContainer;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.common.*;
import java.util.List;

public final class SkillActivity extends AppCompatActivity {
    private final SkillRepository skills=new SkillRepository(AppContainer.API);
    private RequestViewModel model;
    private LinearLayout content;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_skills);
        EdgeInsets.apply(this,R.id.skills_root);
        ((MaterialToolbar)findViewById(R.id.skills_toolbar)).setNavigationOnClickListener(v->finish());
        content=findViewById(R.id.skills_content);
        model=new ViewModelProvider(this,new RequestViewModel.Factory(AppContainer.REPOSITORY,AppContainer.IO))
                .get(RequestViewModel.class);
        findViewById(R.id.skills_reload).setOnClickListener(v->load());
        if(model.cache.containsKey("changed")) setResult(RESULT_OK);
        model.state.observe(this,s->{
            if(s==null) return;
            findViewById(R.id.skills_loading).setVisibility(s.busy?View.VISIBLE:View.INVISIBLE);
            findViewById(R.id.skills_reload).setEnabled(!s.busy);
            if(s.busy) {
                // A refresh queued on the shared IO executor must run after any pending write.
                if(!"load".equals(s.action)) setResult(RESULT_OK);
                content.removeAllViews();
                return;
            }
            if(s.unauthorized) {
                startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK|Intent.FLAG_ACTIVITY_NEW_TASK));
                finish();
                return;
            }
            if(s.error!=null) {
                label(content,s.error,false);
                if (!"load".equals(s.action)) button(content,R.string.skill_back,v->finish());
                return;
            }
            if("load".equals(s.action)) {
                render((List<Sport>)s.value);
                return;
            }
            setResult(RESULT_OK);
            model.cache.put("changed",true);
            Toast.makeText(this,"survey".equals(s.action)?R.string.survey_sent:R.string.appeal_sent,Toast.LENGTH_SHORT).show();
            load();
        });
        if(model.state.getValue()==null) load();
    }

    private void load() { model.run("load",skills::load); }

    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }

    private void label(LinearLayout parent,String value,boolean heading) {
        TextView text=new TextView(this);
        text.setTextAppearance(heading?R.style.TextAppearance_TKSport_Title:R.style.TextAppearance_TKSport_Body);
        text.setText(value);
        text.setPadding(0,dp(heading?10:3),0,dp(6));
        if(heading && parent.getChildCount()==0) {
            PanelStyle.heading(text,R.drawable.ic_level);
            text.setTextSize(20);
        }
        parent.addView(text);
    }

    private void button(LinearLayout parent,int title,View.OnClickListener click) {
        MaterialButton button=new MaterialButton(this);
        button.setText(title);
        button.setOnClickListener(click);
        parent.addView(button,LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private void render(List<Sport> sports) {
        content.removeAllViews();
        if(sports.isEmpty()) label(content,getString(R.string.skill_empty),false);
        for(Sport sport:sports) {
            MaterialCardView card=new MaterialCardView(this);
            LinearLayout.LayoutParams box=new LinearLayout.LayoutParams(-1,-2);
            box.bottomMargin=dp(16);
            content.addView(card,box);
            LinearLayout section=new LinearLayout(this);
            section.setOrientation(LinearLayout.VERTICAL);
            section.setPadding(dp(16),dp(8),dp(16),dp(16));
            card.addView(section,-1,-2);
            label(section,sport.name,true);
            label(section,sport.rating,false);
            if(sport.eligible) button(section,R.string.survey_title,v->survey(sport));
            label(section,getString(R.string.skill_history),true);
            if(sport.history.isEmpty()) label(section,getString(R.string.skill_empty),false);
            for(Result row:sport.history) {
                label(section,row.title,true);
                label(section,row.detail,false);
                if(row.status!=null) label(section,status(row.status),false);
                else if(row.assessment>0) button(section,R.string.appeal_title,v->appeal(row));
            }
        }
    }

    private String status(String code) {
        switch(code) {
            case "Corrected": return "Đã điều chỉnh điểm";
            case "Kept": return "Giữ nguyên kết quả";
            case "UnderReview": return "Đang xem xét khiếu nại";
            default: return "Đã gửi khiếu nại";
        }
    }

    private void survey(Sport sport) {
        NumberPicker picker=new NumberPicker(this);
        picker.setMinValue(1);
        picker.setMaxValue(10);
        picker.setWrapSelectorWheel(false);
        picker.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        new MaterialAlertDialogBuilder(this).setTitle(R.string.survey_title)
                .setMessage(getString(R.string.survey_hint,sport.name)).setView(picker)
                .setNegativeButton(R.string.api_cancel,null)
                .setPositiveButton(R.string.skill_send,(d,w)->{
                    int score=picker.getValue();
                    model.run("survey",()->skills.survey(sport.id,score));
                }).show();
    }

    private void appeal(Result row) {
        EditText reason=new EditText(this);
        reason.setHint(R.string.appeal_reason);
        reason.setMinLines(3);
        reason.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
        String key="reason"+row.assessment;
        reason.setText((String)model.cache.get(key));
        var dialog=new MaterialAlertDialogBuilder(this).setTitle(R.string.appeal_title)
                .setMessage(row.title).setView(reason).setNegativeButton(R.string.api_cancel,null)
                .setPositiveButton(R.string.skill_send,null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            String value=reason.getText().toString().trim();
            if(value.isEmpty()) { reason.setError(getString(R.string.appeal_reason)); return; }
            model.cache.put(key,value);
            dialog.dismiss();
            model.run("appeal",()->skills.appeal(row.assessment,value));
        });
    }
}