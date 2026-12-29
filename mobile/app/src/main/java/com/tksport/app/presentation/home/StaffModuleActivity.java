package com.tksport.app.presentation.home;

import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.print.PrintManager;
import android.webkit.*;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tksport.app.R;
import com.tksport.app.di.AppContainer;
import com.tksport.app.domain.repository.ApiException;
import com.tksport.app.presentation.auth.LoginActivity;
import com.tksport.app.presentation.common.EdgeInsets;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static com.tksport.app.data.repository.RefereeRepository.body;

public final class StaffModuleActivity extends AppCompatActivity {
    private static final String ORIGIN="https://staff.tksport.invalid", PAGE=ORIGIN+"/index.html";
    private WebView view;
    private int page;
    boolean manager,owner;
    private String role(){return owner?"Owner":manager?"Manager":"Staff";}
    private JSONObject user;
    private WebMessagePort channel;
    private PermissionRequest camera;
    private ValueCallback<Uri[]> chooser;
    private String invoice;
    private final ActivityResultLauncher<String> permission=registerForActivityResult(new ActivityResultContracts.RequestPermission(),ok->{
        if(camera!=null){if(ok)camera.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});else camera.deny();camera=null;}
    });
    private final ActivityResultLauncher<Intent> files=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),r->{
        if(chooser!=null){
            Uri uri=r.getResultCode()==RESULT_OK&&r.getData()!=null?r.getData().getData():null;
            chooser.onReceiveValue(uri!=null&&"content".equals(uri.getScheme())?new Uri[]{uri}:null);chooser=null;
        }
    });
    private final ActivityResultLauncher<Intent> save=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),r->{
        String text=invoice;invoice=null;
        if(r.getResultCode()!=RESULT_OK||r.getData()==null||r.getData().getData()==null)return;
        Uri uri=r.getData().getData();
        AppContainer.IO.execute(()->{
            try(OutputStream out=getContentResolver().openOutputStream(uri)){
                if(text!=null)out.write(text.getBytes(StandardCharsets.UTF_8));
                else try(InputStream in=getAssets().open("staff/template.xlsx")){
                    byte[] buffer=new byte[8192];int n;
                    while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
                }
                runOnUiThread(()->error("Đã lưu tệp."));
            }catch(Exception e){runOnUiThread(()->error("Không lưu được tệp."));}
        });
    });
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        page=getIntent().getIntExtra("page",-1);
        owner=getIntent().getBooleanExtra("owner",false);
        manager=!owner&&getIntent().getBooleanExtra("manager",false);
        String[] titles=owner?OwnerActivity.PAGES:manager?ManagerActivity.PAGES:StaffActivity.PAGES;
        if(page<0||page>=titles.length){finish();return;}
        if(saved!=null)invoice=saved.getString("invoice");
        setContentView(R.layout.activity_staff_module);
        EdgeInsets.apply(this,R.id.staff_root);
        MaterialToolbar bar=findViewById(R.id.staff_bar);
        bar.setTitle(titles[page]);bar.setNavigationOnClickListener(v->finish());
        view=findViewById(R.id.staff_view);
        boolean inbox=page==titles.length-1;
        new WorkNotices(this,bar,role(),inbox,inbox?snapshot->{
            if(channel!=null)view.evaluateJavascript("window.dispatchEvent(new Event('focus'))",null);
        }:null);
        WebSettings settings=view.getSettings();
        settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
        settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(false);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        view.setWebChromeClient(new Chrome());
        view.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
                Uri uri=r.getUrl();
                if("GET".equals(r.getMethod())&&ORIGIN.equals(uri.getScheme()+"://"+uri.getAuthority())){
                    try{
                        String path=uri.getPath();
                        if(path.matches("/(index[.]html|staff[.](js|css))")){
                            String mime=path.endsWith("html")?"text/html":path.endsWith("css")?"text/css":"application/javascript";
                            return new WebResourceResponse(mime,"UTF-8",getAssets().open("staff"+path));
                        }
                        String[] parts=path.split("/");
                        byte[] bytes=null;
                        if(path.matches("/api/products/[0-9]+/image"))bytes=AppContainer.API.image(Long.parseLong(parts[3]));
                        if(path.matches("/api/ticket-aftercare/tickets/[0-9]+/messages/[0-9]+/image"))
                            bytes=AppContainer.API.supportImage(Long.parseLong(parts[4]),Long.parseLong(parts[6]));
                        if(bytes!=null)return new WebResourceResponse("image/jpeg",null,new ByteArrayInputStream(bytes));
                    }catch(Exception ignored){}
                }
                return new WebResourceResponse("text/plain","UTF-8",404,"Not Found",null,null);
            }
            @Override public void onPageFinished(WebView w,String url){
                if(!PAGE.equals(url)||channel!=null||isFinishing()||isDestroyed())return;
                WebMessagePort[] pair=w.createWebMessageChannel();
                channel=pair[0];channel.setWebMessageCallback(new StaffBridge(StaffModuleActivity.this));
                JSONObject init=body("page",page,"refunds",getIntent().getBooleanExtra("refunds",false),"user",body("id",user.optLong("id"),"fullName",user.optString("fullName"),"role",role(),"venueId",user.optLong("venueId"),"selectedVenueId",user.optLong("selectedVenueId")),
                    "order",getIntent().getLongExtra("order",0));
                w.postWebMessage(new WebMessage(init.toString(),new WebMessagePort[]{pair[1]}),Uri.parse(ORIGIN));
            }
        });
        AppContainer.IO.execute(()->{
            try{
                JSONObject account=AppContainer.REPOSITORY.mobileAccount();
                if(!role().equalsIgnoreCase(account.getString("role")))throw new ApiException(403,"Sai vai trò");
                runOnUiThread(()->{if(!isDestroyed()&&!isFinishing()){user=account;view.loadUrl(PAGE);}});
            }catch(Exception e){runOnUiThread(()->{
                if(isDestroyed()||isFinishing())return;
                if(e instanceof ApiException&&((ApiException)e).status==401)signIn();
                else{error("Không xác minh được phiên đăng nhập.");finish();}
            });}
        });
    }
    private final class Chrome extends WebChromeClient {
        @Override public boolean onShowFileChooser(WebView w,ValueCallback<Uri[]> callback,FileChooserParams params){
            if(chooser!=null)chooser.onReceiveValue(null);
            chooser=callback;
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
            boolean image=String.join(",",params.getAcceptTypes()).contains("image");
            files.launch(i.setType(image?"image/*":"*/*"));return true;
        }
        @Override public void onPermissionRequest(PermissionRequest request){
            if(owner||page!=3||camera!=null||!ORIGIN.equals(request.getOrigin().toString().replaceAll("/$",""))
                ||!java.util.Arrays.asList(request.getResources()).contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)){
                request.deny();return;
            }
            if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)
                request.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
            else{camera=request;permission.launch(Manifest.permission.CAMERA);}
        }
        @Override public void onPermissionRequestCanceled(PermissionRequest request){if(camera==request)camera=null;}
    }
    private final ActivityResultLauncher<Intent> ownerDetail=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),r->{
        if(owner&&page==8&&view!=null)view.evaluateJavascript("window.dispatchEvent(new Event('owner-refresh'))",null);
    });
    void action(JSONObject request){
        switch(request.optString("action")){
            case "ownerDetail":
                if(!owner||page!=8&&page!=9)return;
                String name=request.optString("name");
                for(int target:new int[]{3,4,6,7})if(OwnerActivity.PAGES[target].equals(name)){
                    ownerDetail.launch(new Intent(this,StaffModuleActivity.class).putExtra("owner",true)
                        .putExtra("page",target).putExtra("refunds",page==8&&target==3));
                    break;
                }
                break;
            case "personnel":
                if(manager)startActivity(new Intent(this,StaffModuleActivity.class).putExtra("manager",true).putExtra("page",6));
                break;
            case "orders":case "shifts":
                if(owner||manager)return;
                startActivity(new Intent(this,StaffModuleActivity.class).putExtra("page","orders".equals(request.optString("action"))?2:0)
                    .putExtra("order",request.optLong("id")));break;
            case "external":
                Uri uri=Uri.parse(request.optString("url"));
                if("https".equals(uri.getScheme())&&uri.getHost()!=null&&uri.getUserInfo()==null)
                    new MaterialAlertDialogBuilder(this).setMessage("Mở hướng dẫn chuyển khoản trên "+uri.getHost()+"?")
                        .setNegativeButton("Hủy",null).setPositiveButton("Mở",(d,w)->{
                            try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}catch(ActivityNotFoundException e){error("Không tìm thấy trình duyệt.");}
                        }).show();
                break;
            case "print":
                PrintManager printer=(PrintManager)getSystemService(PRINT_SERVICE);
                if(printer!=null)printer.print("TK Sport",view.createPrintDocumentAdapter("TK Sport"),null);
                break;
            case "invoice":case "template":
                invoice=request.has("text")?request.optString("text"):null;
                save.launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(invoice==null?"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet":"text/plain")
                    .putExtra(Intent.EXTRA_TITLE,invoice==null?"nhap-kho-mau.xlsx":request.optString("name","hoa-don.txt")));break;
        }
    }
    void signIn(){startActivity(new Intent(this,LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));}
    void error(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    @Override protected void onSaveInstanceState(Bundle out){out.putString("invoice",invoice);super.onSaveInstanceState(out);}
    @Override protected void onDestroy(){
        if(chooser!=null)chooser.onReceiveValue(null);
        if(channel!=null)channel.close();
        if(view!=null)view.destroy();
        super.onDestroy();
    }
}
