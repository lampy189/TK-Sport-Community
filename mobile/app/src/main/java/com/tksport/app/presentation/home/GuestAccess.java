package com.tksport.app.presentation.home;

import android.app.Activity;
import android.content.Intent;
import android.view.MenuItem;
import com.google.android.material.appbar.MaterialToolbar;
import com.tksport.app.R;
import com.tksport.app.presentation.auth.LoginActivity;

final class GuestAccess {
    private GuestAccess(){}
    static boolean active(Activity screen){
        return screen instanceof GuestActivity || screen.getIntent().getBooleanExtra("guest",false);
    }
    static Intent to(Activity screen,Class<? extends Activity> target){
        return new Intent(screen,target).putExtra("guest",active(screen));
    }
    static void login(Activity screen){
        screen.startActivity(new Intent(screen,LoginActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }
    static void menu(Activity screen,MaterialToolbar bar){
        if(!active(screen))return;
        MenuItem signIn=bar.getMenu().add(R.string.guest_login);
        if(!(screen instanceof GuestActivity))signIn.setIcon(R.drawable.ic_nav_profile);
        signIn.setOnMenuItemClickListener(item->{
            login(screen);return true;
        }).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        if(!(screen instanceof SupportActivity)){
            bar.getMenu().add(R.string.assistant_title).setIcon(R.drawable.ic_spark)
                .setOnMenuItemClickListener(item->{
                    screen.startActivity(to(screen,SupportActivity.class));return true;
                }).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        }
        if(!(screen instanceof GuestActivity)){
            bar.getMenu().add(R.string.nav_home).setOnMenuItemClickListener(item->{
                screen.startActivity(new Intent(screen,GuestActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
                return true;
            });
        }
    }
}
