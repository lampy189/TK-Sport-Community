package com.tksport.app;

import android.app.*;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.*;
import android.webkit.WebView;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.*;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.di.*;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.home.*;
import org.json.JSONObject;
import org.junit.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;

public abstract class PersonnelJourney {
    protected final Instrumentation runner=InstrumentationRegistry.getInstrumentation();
    protected final List<String> calls=new CopyOnWriteArrayList<>();
    @After public void stop()throws Exception{
        runner.runOnMainSync(()->{
            for(Stage stage:new Stage[]{Stage.RESUMED,Stage.PAUSED,Stage.STOPPED})
                for(Activity a:new ArrayList<>(ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage)))a.finish();
        });
        runner.waitForIdleSync();AppContainer.IO.submit(()->{}).get();VariantApi.fixture=null;
    }
    protected View find(View v,String label){
        if(v instanceof TextView&&label.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            View child=find(((ViewGroup)v).getChildAt(i),label);if(child!=null)return child;
        }
        return null;
    }
    protected void open(String title)throws Exception{
        for(int i=0;i<100;i++){
            boolean[] done={false};
            runner.runOnMainSync(()->{
                for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                    if(a instanceof StaffActivity){
                        View b=find(a.getWindow().getDecorView(),title);
                        if(b!=null){done[0]=true;b.performClick();}
                    }
            });
            if(done[0])return;
            SystemClock.sleep(100);
        }
        fail(title+calls);
    }
    protected String js(String script)throws Exception{
        ArrayBlockingQueue<String> result=new ArrayBlockingQueue<>(1);
        runner.runOnMainSync(()->{
            for(Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                if(a instanceof StaffModuleActivity){
                    WebView w=a.findViewById(R.id.staff_view);w.evaluateJavascript(script,result::offer);return;
                }
            result.offer("");
        });
        return result.poll(2,TimeUnit.SECONDS);
    }
    protected void waitFor(String path,String value)throws Exception{
        String content="";
        for(int i=0;i<85;i++){
            SystemClock.sleep(120);
            content=js("document.body?.innerText");
            if(content!=null&&content.contains(value)&&calls.toString().contains(path)&&!content.contains("Không hiển thị được"))return;
        }
        fail(calls+" "+content);
    }
    protected void capture(String name)throws Exception{
        if(!"true".equals(InstrumentationRegistry.getArguments().getString("screens")))return;
        SystemClock.sleep(500);
        Bitmap b=runner.getUiAutomation().takeScreenshot();
        try(FileOutputStream out=new FileOutputStream(new File(runner.getTargetContext().getFilesDir(),(this instanceof OwnerJourneyTest?"owner-":this instanceof ManagerJourneyTest?"manager-":"staff-")+name+".png"))){
            Bitmap.createScaledBitmap(b,320,b.getHeight()*320/b.getWidth(),true).compress(Bitmap.CompressFormat.PNG,100,out);
        }
    }
}

