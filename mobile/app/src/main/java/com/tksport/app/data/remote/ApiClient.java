package com.tksport.app.data.remote;
import com.tksport.app.BuildConfig;
import com.tksport.app.domain.repository.ApiException;
import org.json.JSONObject;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public class ApiClient {
    private final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ORIGINAL_SERVER);
    public synchronized void clear() { cookies.getCookieStore().removeAll(); }
    public String request(String method,String path,JSONObject body,String key) throws Exception {
        String token = null;
        if (!method.equals("GET")) token = new JSONObject(request("GET","/api/auth/csrf",null,null)).getString("token");
        byte[] data = send(method,path,body,token,key);
        return data.length == 0 ? "{}" : new String(data,StandardCharsets.UTF_8);
    }
    // Route only the development emulator socket. TLS, Host and cookie scope stay localhost.
    public static boolean emulatorBackend() {
        return BuildConfig.DEBUG && "https://localhost:7207".equals(BuildConfig.API_BASE_URL)
                && ("ranchu".equals(android.os.Build.HARDWARE) || "goldfish".equals(android.os.Build.HARDWARE)
                || android.os.Build.MODEL.startsWith("sdk_gphone"));
    }

    public static final String LOCAL_NETWORK="android.permission.ACCESS_LOCAL_NETWORK";
    private static volatile boolean direct;
    public static boolean directRoute() { return direct; }

    public static void updateDebugRoute(android.content.Context context) {
        direct=emulatorBackend() && (android.os.Build.VERSION.SDK_INT<37 ||
                context.checkSelfPermission(LOCAL_NETWORK)==android.content.pm.PackageManager.PERMISSION_GRANTED);
    }

    private static final okhttp3.OkHttpClient HTTP = new okhttp3.OkHttpClient.Builder()
            .dns(host -> direct && "localhost".equals(host)
                    ? Collections.singletonList(InetAddress.getByAddress(new byte[]{10,0,2,2}))
                    : okhttp3.Dns.SYSTEM.lookup(host))
            .followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .connectTimeout(15,java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(20,java.util.concurrent.TimeUnit.SECONDS)
            .build();

    public static okhttp3.OkHttpClient transport() { return HTTP; }

    private final java.util.concurrent.ConcurrentMap<Thread,okhttp3.Call> streams=new java.util.concurrent.ConcurrentHashMap<>();
    public void cancelNotifications(Thread thread){
        if(thread==null)return;
        okhttp3.Call active=streams.get(thread);
        if(active!=null)active.cancel();
    }
    public void watchNotifications(java.util.function.Consumer<JSONObject> receive) throws Exception {
        URI uri=URI.create(BuildConfig.API_BASE_URL+"/api/notifications/stream");
        okhttp3.Request request=new okhttp3.Request.Builder().url(uri.toString())
                .header("Accept","text/event-stream").header("Cookie",cookieHeader(uri)).build();
        okhttp3.Call call=HTTP.newCall(request);
        streams.put(Thread.currentThread(),call);
        try(okhttp3.Response response=call.execute()){
            if(response.code()!=200)throw new ApiException(response.code(),"Không thể cập nhật thông báo.");
            try(BufferedReader reader=new BufferedReader(response.body().charStream())){
                String line;
                while(!Thread.currentThread().isInterrupted()&&(line=reader.readLine())!=null) {
                    if(line.startsWith("data:"))receive.accept(new JSONObject(line.substring(5).trim()));
                }
            }
        }finally{streams.remove(Thread.currentThread());}
    }
    public byte[] supportImage(long ticket,long message) throws Exception {
        if(ticket<=0||message<=0)throw new IOException("Ảnh không hợp lệ.");
        return send("GET","/api/ticket-aftercare/tickets/"+ticket+"/messages/"+message+"/image",null,null,null);
    }

    public byte[] avatar(String path) throws Exception {
        if (path.startsWith("https://")) {
            URL url = new URL(path);
            String host = url.getHost().toLowerCase(Locale.ROOT);
            if (!host.endsWith(".googleusercontent.com") || url.getUserInfo()!=null || url.getPort()!=-1)
                throw new IOException("Nguồn ảnh không được hỗ trợ");
            HttpURLConnection remote = (HttpURLConnection)url.openConnection();
            remote.setInstanceFollowRedirects(false);
            remote.setConnectTimeout(8000);
            remote.setReadTimeout(8000);
            try {
                if (remote.getResponseCode()!=200) throw new IOException("Không tải được ảnh");
                return read(remote.getInputStream());
            } finally { remote.disconnect(); }
        }
        if (!path.matches("/api/profile/avatars/[a-zA-Z0-9_.-]+")) throw new IOException("Ảnh không hợp lệ");
        return send("GET",path,null,null,null);
    }
    public byte[] image(long id) throws Exception {return send("GET","/api/products/"+id+"/image",null,null,null);}
    public String putLateEntry(long session,boolean paused)throws Exception{
        return putSpecial("/api/late-entry/"+session+"/paused",okhttp3.RequestBody.create(
            Boolean.toString(paused),okhttp3.MediaType.get("application/json")));
    }
    public String putProductImage(long product,String type,byte[] bytes)throws Exception{
        if(!type.matches("image/(jpeg|png|webp)")||bytes.length==0||bytes.length>2097152)
            throw new ApiException(400,"Chọn ảnh JPG, PNG hoặc WebP tối đa 2 MB.");
        okhttp3.RequestBody file=okhttp3.RequestBody.create(bytes,okhttp3.MediaType.get(type));
        return putSpecial("/api/products/"+product+"/image",new okhttp3.MultipartBody.Builder()
            .setType(okhttp3.MultipartBody.FORM).addFormDataPart("file","photo."+type.substring(6),file).build());
    }
    private String putSpecial(String path,okhttp3.RequestBody payload)throws Exception{
        String token=new JSONObject(request("GET","/api/auth/csrf",null,null)).getString("token");
        byte[] result=send("PUT",path,null,token,null,payload);
        return result.length==0?"{}":new String(result,StandardCharsets.UTF_8);
    }
    private byte[] send(String method,String path,JSONObject body,String token,String key) throws Exception {
        return send(method,path,body,token,key,null);
    }
    private byte[] send(String method,String path,JSONObject body,String token,String key,okhttp3.RequestBody custom) throws Exception {
        URI uri = URI.create(BuildConfig.API_BASE_URL + path);
        okhttp3.Request.Builder request=new okhttp3.Request.Builder().url(uri.toString())
                .header("Accept","application/json").header("X-TKSC-Request","1");
        String header=cookieHeader(uri);
        if(!header.isEmpty())request.header("Cookie",header);
        if(token!=null)request.header("X-CSRF-TOKEN",token);
        if(key!=null)request.header("Idempotency-Key",key);
        okhttp3.RequestBody payload=custom;
        if(custom==null&&!method.equals("GET")&&(!method.equals("DELETE")||body!=null))
            payload=okhttp3.RequestBody.create(body==null?"{}":body.toString(),okhttp3.MediaType.get("application/json; charset=utf-8"));
        okhttp3.OkHttpClient client=("/api/player/chatbot/ask".equals(path)||"/api/chatbot/ask".equals(path))
                ? HTTP.newBuilder().readTimeout(60,java.util.concurrent.TimeUnit.SECONDS).build():HTTP;
        try(okhttp3.Response response=client.newCall(request.method(method,payload).build()).execute()){
            int status=response.code();
            storeCookies(uri,response.headers().toMultimap());
            if(status>=300 && status<400) throw new ApiException(status,"API trả chuyển hướng ngoài cấu hình. Kiểm tra địa chỉ HTTPS của backend.");
            InputStream stream=response.body().byteStream();
            byte[] bytes=read(stream);
            if(status>=400) {
                if(status==401) clear();
                String message = status==401?"Phiên đăng nhập đã hết hạn.":status==403?"Tài khoản không có quyền thực hiện thao tác này.":"Không thể xử lý yêu cầu ("+status+").";
                try {JSONObject error=new JSONObject(new String(bytes,StandardCharsets.UTF_8));message=error.optString("message",error.optString("code",message));}catch(Exception ignored){}
                if ("invalid_login_challenge".equals(message)) {
                    message = "Phiên xác minh Google không còn hợp lệ. Hãy bấm đăng nhập lại.";
                }
                throw new ApiException(status,message,new String(bytes,StandardCharsets.UTF_8));
            }
            return bytes;
        }
    }
    synchronized void storeCookies(URI uri, Map<String,List<String>> headers) throws IOException {
        cookies.put(uri, headers);
        // Android parses Max-Age as a version 1 cookie and quotes the nonce.
        // Use plain name=value on the wire while retaining expiry and scope.
        for (HttpCookie cookie : cookies.getCookieStore().get(uri)) {
            if ("TKSC.MobileChallenge".equals(cookie.getName())
                    || "__Host-TKSC.MobileChallenge".equals(cookie.getName())) {
                cookie.setVersion(0);
            }
        }
    }
    synchronized String cookieHeader(URI uri) throws IOException {
        List<String> values = cookies.get(uri, Collections.emptyMap()).get("Cookie");
        return values == null ? "" : String.join("; ", values);
    }
    private byte[] read(InputStream stream) throws IOException {
        if(stream==null)return new byte[0];
        try(InputStream in=stream;ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] buffer=new byte[8192]; int n;
            while((n=in.read(buffer))!=-1){if(out.size()+n>4*1024*1024)throw new IOException("Phản hồi API quá lớn.");out.write(buffer,0,n);}
            return out.toByteArray();
        }
    }
}
