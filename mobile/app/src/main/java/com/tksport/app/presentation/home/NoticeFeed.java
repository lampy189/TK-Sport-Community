package com.tksport.app.presentation.home;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import com.google.android.material.snackbar.Snackbar;
import com.tksport.app.di.AppContainer;
import com.tksport.app.domain.repository.ApiException;
import org.json.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Active only while this screen is in the foreground. */
final class NoticeFeed implements DefaultLifecycleObserver {
    private final AppCompatActivity screen;
    private final Consumer<JSONObject> receive;
    private final Runnable open,expired,offline;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile int generation;
    private volatile Thread reading;
    private Future<?> job;
    private long newest=-1;
    private String snapshot="";
    private Snackbar banner;

    NoticeFeed(AppCompatActivity screen,Consumer<JSONObject> receive,Runnable open,Runnable expired,Runnable offline){
        this.screen=screen;this.receive=receive;this.open=open;this.expired=expired;this.offline=offline;
        screen.getLifecycle().addObserver(this);
    }
    @Override public void onResume(LifecycleOwner owner){
        int session=++generation;
        job=worker.submit(()->{
            reading=Thread.currentThread();
            try{
                while(session==generation&&!Thread.currentThread().isInterrupted()){
                    try{
                        AppContainer.API.watchNotifications(page->deliver(session,page));
                    }catch(Exception error){
                        if(session!=generation||expired(session,error))return;
                        try{
                            deliver(session,new JSONObject(AppContainer.API.request("GET","/api/notifications",null,null)));
                        }catch(Exception fallback){
                            if(expired(session,fallback))return;
                            screen.runOnUiThread(()->{if(session==generation)offline.run();});
                        }
                    }
                    if(session!=generation)return;
                    try{Thread.sleep(3000);}catch(InterruptedException stop){return;}
                }
            }finally{reading=null;}
        });
    }
    private boolean expired(int token,Exception failure){
        if(!(failure instanceof ApiException)||((ApiException)failure).status!=401)return false;
        screen.runOnUiThread(()->{if(token==generation)expired.run();});return true;
    }
    private void deliver(int token,JSONObject page){
        JSONArray items=page.optJSONArray("items");
        if(items==null)return;
        screen.runOnUiThread(()->{
            if(token!=generation||screen.isFinishing())return;
            long highest=0;
            JSONObject incoming=null;
            for(int i=0;i<items.length();i++){
                JSONObject row=items.optJSONObject(i);
                if(row==null)continue;
                long id=row.optLong("id");highest=Math.max(highest,id);
                if(newest>=0&&id>newest&&"unread".equalsIgnoreCase(row.optString("status"))
                    &&(incoming==null||id>incoming.optLong("id")))incoming=row;
            }
            newest=Math.max(newest,highest);
            String next=page.toString();
            if(!snapshot.equals(next)){snapshot=next;receive.accept(page);}
            if(incoming!=null&&open!=null){
                banner=Snackbar.make(screen.findViewById(android.R.id.content),incoming.optString("title","Thông báo mới"),6000);
                banner.setAction("Xem",v->open.run()).show();
            }
        });
    }
    @Override public void onPause(LifecycleOwner owner){
        generation++;snapshot="";newest=-1;
        if(banner!=null)banner.dismiss();
        if(job!=null)job.cancel(true);
        AppContainer.API.cancelNotifications(reading);
    }
    @Override public void onDestroy(LifecycleOwner owner){worker.shutdownNow();}
}
