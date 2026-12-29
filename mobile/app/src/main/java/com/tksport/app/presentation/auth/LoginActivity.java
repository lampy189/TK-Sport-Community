package com.tksport.app.presentation.auth;
import android.content.Intent;
import android.os.*;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.credentials.*;
import androidx.credentials.exceptions.GetCredentialException;
import com.google.android.libraries.identity.googleid.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.*;
import com.tksport.app.R;
import com.tksport.app.BuildConfig;
import com.tksport.app.di.AppContainer;
import com.tksport.app.domain.model.ApiModels.*;
import com.tksport.app.presentation.common.*;
import com.tksport.app.presentation.home.MainActivity;
import java.util.*;
public class LoginActivity extends AppCompatActivity {
    private final androidx.activity.result.ActivityResultLauncher<String> localNetwork =
        registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(), granted -> {
            com.tksport.app.data.remote.ApiClient.updateDebugRoute(this);
            this.model.run("resume",()->this.model.repository.resume());
        });

    private void connect() {
        com.tksport.app.data.remote.ApiClient.updateDebugRoute(this);
        if (android.os.Build.VERSION.SDK_INT>=37 && com.tksport.app.data.remote.ApiClient.emulatorBackend()
                && checkSelfPermission(com.tksport.app.data.remote.ApiClient.LOCAL_NETWORK)!=android.content.pm.PackageManager.PERMISSION_GRANTED
                && !getPreferences(MODE_PRIVATE).getBoolean("askedLocalNetwork",false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("askedLocalNetwork",true).apply();
            localNetwork.launch(com.tksport.app.data.remote.ApiClient.LOCAL_NETWORK);
            return;
        }
        this.model.run("resume",()->this.model.repository.resume());
    }
    private RequestViewModel model;
    private List<Center> centers=new ArrayList<>();
    private long centerId=-1;
    private MaterialAutoCompleteTextView input;
    private TextView status;
    private CancellationSignal googleCancellation;
    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);WindowCompat.enableEdgeToEdge(getWindow());setContentView(R.layout.activity_login);EdgeInsets.apply(this,R.id.main);
        model=new ViewModelProvider(this,new RequestViewModel.Factory(AppContainer.REPOSITORY,AppContainer.IO)).get(RequestViewModel.class);
        if(saved!=null)centerId=saved.getLong("center",-1);
        input=findViewById(R.id.center_input);status=findViewById(R.id.login_status);
        input.setOnItemClickListener((p,v,index,id)->{centerId=centers.get(index).id;((TextInputLayout)findViewById(R.id.center_layout)).setError(null);});
        View.OnClickListener signIn=v->{if(validCenter())model.run("challenge",()->model.repository.challenge());};
        findViewById(R.id.google_login).setOnClickListener(signIn);findViewById(R.id.email_login).setVisibility(android.view.View.GONE);
        findViewById(R.id.guest_browse).setOnClickListener(v->openGuest());
        findViewById(R.id.login_retry).setOnClickListener(v->connect());
        if(BuildConfig.DEBUG){
            demoButton(R.id.dev_login,"Player");
            demoButton(R.id.ref_login,"Referee");
            demoButton(R.id.staff_login,"Staff");
            demoButton(R.id.manager_login,"Manager");
            demoButton(R.id.owner_login,"Owner");
        }
        model.state.observe(this,s->{if(s==null)return;busy(s.busy);if(s.busy){status.setText(R.string.api_loading);return;}
            status.setText(s.error==null?"":s.error);
            if(s.error!=null){model.consume();return;}
            if(s.action.equals("resume")){model.consume();if(Boolean.TRUE.equals(s.value)){enterAccount();}else {com.tksport.app.presentation.home.SportMessagingService.signOut(this);loadCenters();if(Intent.ACTION_MAIN.equals(getIntent().getAction())){getIntent().setAction(null);openGuest();}}return;}
            if(s.action.equals("centers")){centers=(List<Center>)s.value;renderCenters();}
            else if(s.action.equals("challenge")){Challenge challenge=(Challenge)s.value;model.consume();startGoogle(challenge);return;}
            else if(s.action.equals("login")){model.consume();enterAccount();return;}
            model.consume();
        });
        if(model.cache.containsKey("centers")){centers=(List<Center>)model.cache.get("centers");renderCenters();}else connect();
    }
    private void openGuest(){
        startActivity(new Intent(this,com.tksport.app.presentation.home.GuestActivity.class));
    }
    private void busy(boolean value){findViewById(R.id.login_progress).setVisibility(value?View.VISIBLE:View.GONE);for(int id:new int[]{R.id.guest_browse,R.id.google_login,R.id.email_login,R.id.dev_login,R.id.ref_login,R.id.staff_login,R.id.manager_login,R.id.owner_login,R.id.login_retry,R.id.center_input})findViewById(id).setEnabled(!value);}
    private boolean validCenter(){if(centerId>0)return true;((TextInputLayout)findViewById(R.id.center_layout)).setError(getString(R.string.login_center_error));return false;}
    private void loadCenters(){model.run("centers",()->model.repository.centers());}
    private void renderCenters(){input.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,centers));boolean found=false;for(Center c:centers)if(c.id==centerId){input.setText(c.name,false);found=true;}if(!found){centerId=-1;input.setText("",false);}if(centers.isEmpty())status.setText(R.string.api_empty);}
    private void startGoogle(Challenge challenge){
        busy(true);googleCancellation=new CancellationSignal();
        GetSignInWithGoogleOption option=new GetSignInWithGoogleOption.Builder(challenge.clientId).setNonce(challenge.nonce).build();
        GetCredentialRequest request=new GetCredentialRequest.Builder().addCredentialOption(option).build();
        CredentialManager.create(this).getCredentialAsync(this,request,googleCancellation,ContextCompat.getMainExecutor(this),new CredentialManagerCallback<GetCredentialResponse,GetCredentialException>(){
            @Override public void onResult(GetCredentialResponse response){if(isDestroyed())return;try{
                Credential credential=response.getCredential();
                if(!(credential instanceof CustomCredential)||(!GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(credential.getType())&&!GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_SIWG_CREDENTIAL.equals(credential.getType())))throw new IllegalArgumentException();
                String token=GoogleIdTokenCredential.createFrom(credential.getData()).getIdToken();
                busy(false);model.run("login",()->{model.repository.login(token,centerId);return true;});
            }catch(Exception e){busy(false);status.setText(R.string.api_no_google);}}
            @Override public void onError(GetCredentialException error){if(isDestroyed())return;busy(false);status.setText(error instanceof androidx.credentials.exceptions.NoCredentialException ? R.string.api_no_account : error instanceof androidx.credentials.exceptions.GetCredentialCancellationException ? R.string.api_google_cancelled : R.string.api_no_google);}
        });
    }
    private void demoButton(int id,String role){
        View button=findViewById(id);
        button.setVisibility(View.VISIBLE);
        button.setOnClickListener(v->developmentLogin(role));
    }
    private void enterAccount(){
        Intent next=new Intent(this,destination());
        long id=AppContainer.REPOSITORY.accountId();
        android.content.SharedPreferences push=getSharedPreferences("devicePush",MODE_PRIVATE);
        long previous=push.getLong("owner",0);
        if(previous>0&&id!=previous)com.tksport.app.presentation.home.SportMessagingService.signOut(this);
        if(destination()!=MainActivity.class)com.tksport.app.presentation.home.SportMessagingService.restore(this,id);
        if(id>0&&id==previous&&id==getIntent().getLongExtra("notificationOwner",0))next.putExtra("push",true);
        startActivity(next);finish();
    }
    private Class<?> destination(){
        if(AppContainer.REPOSITORY.isOwner())return com.tksport.app.presentation.home.OwnerActivity.class;
        if(AppContainer.REPOSITORY.isManager())return com.tksport.app.presentation.home.ManagerActivity.class;
        if(AppContainer.REPOSITORY.isStaff())return com.tksport.app.presentation.home.StaffActivity.class;
        if(AppContainer.REPOSITORY.isReferee())return com.tksport.app.presentation.home.RefereeActivity.class;
        return MainActivity.class;
    }
    private void developmentLogin(String role){
        boolean player=role.equals("Player");
        if(player&&!validCenter())return;EditText email=new EditText(this);email.setHint(R.string.api_dev_email);email.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        new MaterialAlertDialogBuilder(this).setTitle(player?getString(R.string.api_login_dev):"Đăng nhập "+role).setMessage(role.equals("Owner")?"Dùng email chủ sân trên máy chủ Development. Để trống cơ sở để xem toàn chuỗi.":!player?"Dùng email đúng vai trò đã có trên máy chủ Development. Để trống cơ sở để dùng nơi được phân công.":getString(R.string.api_dev_note)).setView(email).setNegativeButton(R.string.api_cancel,null).setPositiveButton(R.string.api_confirm,(d,w)->{String account=email.getText().toString().trim();long center=centerId;model.run("login",()->{if(!player)AppContainer.REPOSITORY.personnelLogin(account,center,role);else model.repository.developmentLogin(account,center);return true;});}).show();}
    @Override protected void onSaveInstanceState(Bundle state){state.putLong("center",centerId);super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){if(googleCancellation!=null)googleCancellation.cancel();super.onDestroy();}
}


