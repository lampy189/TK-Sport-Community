package com.tksport.app.presentation.home;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.*;
import com.tksport.app.R;
import com.tksport.app.data.repository.SupportRepository;
import com.tksport.app.di.AppContainer;
import org.json.JSONObject;
import java.util.Map;

public final class SportMessagingService extends FirebaseMessagingService {
    private static final String CHANNEL="tksport_activity";
    static SharedPreferences prefs(Context ctx){return ctx.getSharedPreferences("devicePush",MODE_PRIVATE);}
    static boolean ready(Context ctx){return !FirebaseApp.getApps(ctx).isEmpty();}
    static boolean allowed(Context ctx){
        return (Build.VERSION.SDK_INT<33||ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
                &&ctx.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }
    static void channel(Context ctx){
        if(Build.VERSION.SDK_INT>=26){
            ctx.getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel(CHANNEL,ctx.getString(R.string.push_channel),NotificationManager.IMPORTANCE_DEFAULT));
        }
    }
    static long currentUser()throws Exception{
        JSONObject me=new JSONObject(AppContainer.API.request("GET","/api/auth/me",null,null));
        return me.getLong("id");
    }
    public static void signOut(Context ctx){
        SharedPreferences pref=prefs(ctx);
        boolean wasOn=pref.getLong("owner",0)>0;
        String token=pref.getString("token","");
        long owner=pref.getLong("owner",0);
        pref.edit().clear().apply();
        if(wasOn&&!token.isEmpty()){
            Runnable unregister=()->{
            try{
                if(currentUser()==owner)AppContainer.API.request("DELETE","/api/notifications/device",
                        new JSONObject().put("token",token),null);
            }catch(Exception ignored){ /* Local token deletion must still work offline. */ }
            };
            if(android.os.Looper.myLooper()==android.os.Looper.getMainLooper())AppContainer.IO.execute(unregister);
            else unregister.run();
        }
        ctx.getSystemService(NotificationManager.class).cancelAll();
        if(wasOn&&ready(ctx)){
            FirebaseMessaging.getInstance().setAutoInitEnabled(false);
            FirebaseMessaging.getInstance().deleteToken();
        }
    }

    public static void restore(Context ctx,long id){
        if(id<=0||prefs(ctx).getLong("owner",0)!=id||!ready(ctx)||!allowed(ctx))return;
        Context app=ctx.getApplicationContext();
        FirebaseMessaging.getInstance().getToken().addOnCompleteListener(task->{
            if(task.isSuccessful()&&prefs(app).getLong("owner",0)==id)registerCurrent(app,task.getResult());
        });
    }
    @Override public void onNewToken(String token){registerCurrent(getApplicationContext(),token);}
    private static void registerCurrent(Context ctx,String token){
        long expected=prefs(ctx).getLong("owner",0);
        if(expected==0||!allowed(ctx))return;
        AppContainer.IO.execute(()->{
            try{
                if(prefs(ctx).getLong("owner",0)==expected&&currentUser()==expected){
                    String old=prefs(ctx).getString("token","");
                    new SupportRepository(AppContainer.API).register(token);
                    if(!old.isEmpty()&&!old.equals(token)){
                        try{AppContainer.API.request("DELETE","/api/notifications/device",new JSONObject().put("token",old),null);}
                        catch(Exception ignored){}
                    }
                    if(prefs(ctx).getLong("owner",0)==expected)prefs(ctx).edit().putString("token",token).apply();
                }
            }catch(Exception ignored){ /* Re-register at the next authenticated launch. */ }
        });
    }

    @Override public void onMessageReceived(RemoteMessage message){
        if(prefs(this).getLong("owner",0)==0||!allowed(this))return;
        channel(this);
        Map<String,String> data=message.getData();
        int id=message.getMessageId()==null?data.hashCode():message.getMessageId().hashCode();
        long owner=prefs(this).getLong("owner",0);
        if(owner<=0)return;
        Intent open=new Intent(this,com.tksport.app.presentation.auth.LoginActivity.class)
                .putExtra("notificationOwner",owner).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent action=PendingIntent.getActivity(this,id,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        String title=data.get("title"),body=data.get("body");
        if(owner!=prefs(this).getLong("owner",0))return;
        Notification safe=new NotificationCompat.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_nav_notifications)
                .setContentTitle(getString(R.string.app_name)).setContentText(getString(R.string.push_notice)).build();
        Notification notification=new NotificationCompat.Builder(this,CHANNEL)
                .setSmallIcon(R.drawable.ic_nav_notifications).setContentTitle(title==null?getString(R.string.app_name):title)
                .setContentText(body==null?getString(R.string.push_notice):body)
                .setContentIntent(action).setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(safe).build();
        getSystemService(NotificationManager.class).notify(id,notification);
    }
}
