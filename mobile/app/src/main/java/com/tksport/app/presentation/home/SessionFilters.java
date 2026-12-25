package com.tksport.app.presentation.home;
import com.tksport.app.domain.model.DisplayTime;

import android.text.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tksport.app.R;
import com.tksport.app.domain.model.ApiModels.Card;
import java.util.*;

final class SessionFilters {
    private final AppCompatActivity activity;
    private final EditText search;
    private final Runnable update;
    private final String[] selected;
    private static final String[] ANY={"Mọi ngày","Mọi giờ","Mọi trình độ","Mọi mức giá"};

    SessionFilters(AppCompatActivity activity,String[] selected,Runnable update) {
        this.activity=activity;
        this.update=update;
        this.selected=selected;
        search=activity.findViewById(R.id.search_session);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable s){update.run();}
        });
        title();
    }

    private static String[] values(Card c) {
        return new String[]{DisplayTime.date(c.slot.day),DisplayTime.hour(c.slot.start)+" – "+DisplayTime.hour(c.slot.end),
                c.slot.band.isEmpty()?"Không giới hạn":c.slot.band,
                c.price<50000?"Dưới 50.000 đ":c.price<=100000?"50.000 – 100.000 đ":"Trên 100.000 đ"};
    }

    boolean matches(Card c) {
        if(!(c.title+" "+c.detail).toLowerCase(Locale.ROOT).contains(search.getText().toString().trim().toLowerCase(Locale.ROOT))) return false;
        String[] values=values(c);
        for(int i=0;i<4;i++) if(selected[i]!=null&&!selected[i].equals(values[i])) return false;
        return true;
    }

    private void title() {
        List<String> active=new ArrayList<>();
        for(String item:selected) if(item!=null) active.add(item);
        ((TextView)activity.findViewById(R.id.filters)).setText(active.isEmpty()?activity.getString(R.string.filter_short):TextUtils.join(" · ",active));
    }

    void clear() {
        Arrays.fill(selected,null);
        search.setText("");
        title();
        update.run();
    }

    void show(List<Card> cards,boolean pickle) {
        LinearLayout form=new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        Spinner[] fields=new Spinner[4];
        for(int i=0;i<4;i++) {
            Set<String> unique=i==0?new TreeSet<>(Comparator.comparing(value->value.length()==10?value.substring(6)+value.substring(3,5)+value.substring(0,2):value)):new TreeSet<>();
            for(Card c:cards) if(c.sport.toLowerCase(Locale.ROOT).contains("pickle")==pickle) unique.add(values(c)[i]);
            List<String> options=new ArrayList<>(unique);
            options.add(0,ANY[i]);
            Spinner field=fields[i]=new Spinner(activity);
            field.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,options));
            field.setSelection(Math.max(0,options.indexOf(selected[i])));
            form.addView(field,-1,(int)(52*activity.getResources().getDisplayMetrics().density));
        }
        ScrollView scroll=new ScrollView(activity);
        scroll.addView(form);
        new MaterialAlertDialogBuilder(activity).setTitle(R.string.filter_title).setView(scroll)
                .setNeutralButton(R.string.filter_clear,(d,w)->clear())
                .setNegativeButton(R.string.api_cancel,null)
                .setPositiveButton(R.string.api_confirm,(d,w)->{
                    for(int i=0;i<4;i++) selected[i]=fields[i].getSelectedItemPosition()==0?null:(String)fields[i].getSelectedItem();
                    title();update.run();
                }).show();
    }
}