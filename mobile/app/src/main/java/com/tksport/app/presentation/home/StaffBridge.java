package com.tksport.app.presentation.home;

import android.webkit.WebMessage;
import android.webkit.WebMessagePort;
import com.tksport.app.di.AppContainer;
import com.tksport.app.domain.repository.ApiException;
import org.json.JSONObject;
import java.util.regex.Pattern;
import static com.tksport.app.data.repository.RefereeRepository.body;

// Only the local Staff bundle gets a message port. Cookies and CSRF stay in ApiClient.
final class StaffBridge extends WebMessagePort.WebMessageCallback {
    private static final Pattern ROUTES=Pattern.compile("/api/(?:notifications|sessions/time-slots|shifts|stock|ticket-aftercare|ticket-recovery|issue-workflow|v1/(?:business-reports|revenue/daily|sport-centers|commerce/goods-orders|store))(?:/[a-zA-Z0-9_-]+)*/?");
    private static final Pattern MANAGEMENT=Pattern.compile("/api/(?:notifications|sessions/(?:manage|time-slots)|stock|ticket-aftercare|ticket-recovery|issue-workflow|operations/(?:overview|feedback|setup|access|courts)|v1/(?:business-reports|revenue/daily|sport-centers|owner-policies|skill-reviews|referee/sessions|commerce/payment/check-in))(?:/[a-zA-Z0-9_-]+)*/?");
    private static final Pattern OWNER=Pattern.compile("/api/(?:notifications|ticket-aftercare|ticket-recovery|issue-workflow|operations/(?:overview|setup|access|venues|courts|personnel)|v1/(?:business-reports|revenue/daily|sport-centers|owner-policies))(?:/[a-zA-Z0-9_-]+)*/?");
    private final StaffModuleActivity activity;
    StaffBridge(StaffModuleActivity screen){activity=screen;}
    static boolean allowed(String method,String path,boolean manager,boolean owner){
        String route=path.split("[?]",2)[0];
        boolean permitted=owner?OWNER.matcher(route).matches():manager?MANAGEMENT.matcher(route).matches():ROUTES.matcher(route).matches();
        if(manager&&route.matches("/api/products/[0-9]+/image"))permitted=method.matches("PUT|DELETE");
        if(manager&&route.equals("/api/late-entry/manage"))permitted=method.equals("GET");
        if(manager&&route.matches("/api/late-entry/[0-9]+/paused"))permitted=method.equals("PUT");
        return method.matches("GET|POST|PUT|DELETE")&&permitted
            &&!path.contains("#")&&!path.contains("\\")&&!path.contains("\n")&&!path.contains("\r");
    }
    @Override public void onMessage(WebMessagePort port,WebMessage message){
        try{
            JSONObject input=new JSONObject(message.getData());
            if(!"request".equals(input.getString("action"))){activity.action(input);return;}
            int id=input.getInt("id");
            AppContainer.IO.execute(()->{
                JSONObject result=exchange(id,input);
                activity.runOnUiThread(()->{
                    if(activity.isDestroyed()||activity.isFinishing())return;
                    if(result.optInt("status")==401){activity.signIn();return;}
                    port.postMessage(new WebMessage(result.toString()));
                });
            });
        }catch(Exception e){activity.error("Không thể thực hiện thao tác.");}
    }
    private JSONObject exchange(int id,JSONObject input){
        try{
            String path=input.getString("path"),method=input.getString("method");
            boolean manager=activity.manager;
            boolean owner=activity.owner;
            if(!allowed(method,path,manager,owner)||!(owner?AppContainer.REPOSITORY.isOwner():manager?AppContainer.REPOSITORY.isManager():AppContainer.REPOSITORY.isStaff()))
                throw new ApiException(403,"Thao tác ngoài phạm vi tài khoản.");
            if(path.matches("/api/late-entry/[0-9]+/paused")){
                String value=input.getString("body");
                if(!value.matches("true|false"))throw new ApiException(400,"Trạng thái không hợp lệ.");
                return body("id",id,"status",200,"text",AppContainer.API.putLateEntry(
                    Long.parseLong(path.split("/")[3]),Boolean.parseBoolean(value)));
            }
            if(method.equals("PUT")&&path.matches("/api/products/[0-9]+/image")){
                byte[] bytes=android.util.Base64.decode(input.getString("photo"),android.util.Base64.DEFAULT);
                return body("id",id,"status",200,"text",AppContainer.API.putProductImage(
                    Long.parseLong(path.split("/")[3]),input.getString("mime"),bytes));
            }
            JSONObject payload=input.isNull("body")?null:new JSONObject(input.getString("body"));
            String key=input.isNull("key")?null:input.getString("key");
            String response=AppContainer.API.request(method,path,payload,key);
            return body("id",id,"status",200,"text",response);
        }catch(ApiException e){
            return body("id",id,"status",e.status,"text",e.responseBody==null?body("message",e.getMessage()).toString():e.responseBody);
        }catch(Exception e){
            return body("id",id,"status",503,"text",body("message","Không kết nối được dịch vụ. Kiểm tra mạng và tải lại.").toString());
        }
    }
}
