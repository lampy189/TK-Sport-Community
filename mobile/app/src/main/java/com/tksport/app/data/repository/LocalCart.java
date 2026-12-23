package com.tksport.app.data.repository;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.*;

public final class LocalCart {
    private final SharedPreferences prefs;
    private final Map<Long,Integer> lines=new LinkedHashMap<>();
    private String key;
    public LocalCart(Context context,String scope) {
        prefs=context.getSharedPreferences("goods_"+scope,Context.MODE_PRIVATE);
        key=prefs.getString("key",UUID.randomUUID().toString());
        for(Map.Entry<String,?> entry:prefs.getAll().entrySet()) {
            if(entry.getValue() instanceof Integer)lines.put(Long.parseLong(entry.getKey()),(Integer)entry.getValue());
        }
    }
    public Map<Long,Integer> snapshot(){return new LinkedHashMap<>(lines);}
    public String key(){return key;}
    public int count(long id){return lines.getOrDefault(id,0);}
    public void set(long id,int value){
        if(value==count(id))return;
        if(value<0||value>Short.MAX_VALUE)throw new IllegalArgumentException();
        if(value==0)lines.remove(id);else lines.put(id,value);
        key=UUID.randomUUID().toString();
        SharedPreferences.Editor edit=prefs.edit().putString("key",key);
        if(value==0)edit.remove(String.valueOf(id));else edit.putInt(String.valueOf(id),value);
        edit.apply();
    }
    public boolean current(String submitted){return submitted.equals(prefs.getString("key",""));}
    public void completed(String submitted){
        if(!current(submitted))return;
        prefs.edit().clear().apply();
        lines.clear();
        key=UUID.randomUUID().toString();
    }
}