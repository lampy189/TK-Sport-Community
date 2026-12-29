package com.tksport.app.presentation.home;

import android.Manifest;
import android.os.Build;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.google.firebase.messaging.FirebaseMessaging;
import com.tksport.app.R;
import com.tksport.app.di.AppContainer;
import com.tksport.app.data.repository.SupportRepository;
import static com.tksport.app.presentation.home.SportMessagingService.*;

final class PushSettings {
    private final androidx.appcompat.app.AppCompatActivity screen;
    private final TextView toggle;
    private final ActivityResultLauncher<String> permission;
    private boolean checked;
    private int generation;

    PushSettings(MainActivity activity){this(activity,activity.findViewById(R.id.push_toggle));}
    PushSettings(androidx.appcompat.app.AppCompatActivity activity,TextView button){
        screen=activity;
        toggle=button;
        permission=screen.registerForActivityResult(new ActivityResultContracts.RequestPermission(),granted->{
            if(granted)enable(true);else toast(R.string.push_denied);
        });
        update();
        toggle.setOnClickListener(v->{
            if(!ready(screen)){toast(R.string.push_missing);return;}
            if(prefs(screen).getLong("owner",0)>0){
                generation++;
                signOut(screen);update();return;
            }
            if(Build.VERSION.SDK_INT>=33&&!allowed(screen))permission.launch(Manifest.permission.POST_NOTIFICATIONS);
            else enable(true);
        });
    }

    void update(){
        toggle.setEnabled(true);
        toggle.setText(prefs(screen).getLong("owner",0)>0?R.string.push_off:R.string.push_on);
    }
    private void toast(int message){Toast.makeText(screen,message,Toast.LENGTH_LONG).show();}
    void signedIn(){
        update();
        long expected=AppContainer.REPOSITORY.accountId();
        long previous=prefs(screen).getLong("owner",0);
        if(previous>0&&expected>0&&expected!=previous){signOut(screen);update();return;}
        if(checked||!ready(screen))return;
        checked=true;
        if(allowed(screen)&&prefs(screen).getLong("owner",0)>0)enable(false);
    }
    private void enable(boolean explicit){
        if(!ready(screen)){toast(R.string.push_missing);return;}
        if(!allowed(screen)){toast(R.string.push_denied);return;}
        channel(screen);
        long expected=AppContainer.REPOSITORY.accountId();
        int version=++generation;
        toggle.setEnabled(false);
        FirebaseMessaging.getInstance().getToken().addOnCompleteListener(task->{
            if(version!=generation||screen.isFinishing()||screen.isDestroyed())return;
            if(!task.isSuccessful()){update();toast(R.string.push_failed);return;}
            AppContainer.IO.execute(()->{
                try{
                    long owner=currentUser();
                    if(owner<=0||owner!=expected||!explicit&&prefs(screen).getLong("owner",0)!=owner){
                        signOut(screen);
                        screen.runOnUiThread(this::update);
                        return;
                    }
                    new SupportRepository(AppContainer.API).register(task.getResult());
                    prefs(screen).edit().putLong("owner",owner).putString("token",task.getResult()).apply();
                    FirebaseMessaging.getInstance().setAutoInitEnabled(true);
                    screen.runOnUiThread(()->{
                        if(version!=generation||screen.isFinishing()||screen.isDestroyed())return;
                        update();
                        if(explicit)toast(R.string.push_ready);
                    });
                }catch(Exception error){
                    screen.runOnUiThread(()->{update();toast(R.string.push_failed);});
                }
            });
        });
    }
}
