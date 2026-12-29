package com.tksport.app.data.repository;
import com.tksport.app.domain.model.DisplayTime;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.domain.model.ApiModels.*;
import com.tksport.app.domain.repository.SportRepository;
import org.json.*;
import java.util.*;
public final class ApiSportRepository implements SportRepository {
    private final ApiClient api;
    public ApiSportRepository(ApiClient api){this.api=api;}
    private JSONObject get(String p)throws Exception{return new JSONObject(api.request("GET",p,null,null));}
    private JSONObject post(String p,JSONObject b)throws Exception{return new JSONObject(api.request("POST",p,b,null));}
    private static String str(JSONObject o,String k){return o.isNull(k)?"":o.optString(k,"");}
    @Override public List<Center> centers()throws Exception {
        JSONObject result=get("/api/auth/centers");JSONArray rows=result.getJSONArray("centers");List<Center> list=new ArrayList<>();
        for(int i=0;i<rows.length();i++){JSONObject o=rows.getJSONObject(i);list.add(new Center(o.getLong("id"),o.getString("name")));}return list;
    }
    @Override public boolean resume() throws Exception {
        try { mobileAccount(); return true; }
        catch(com.tksport.app.domain.repository.ApiException e) { if(e.status==401)return false;throw e; }
    }
    @Override public Challenge challenge()throws Exception{JSONObject o=get("/api/auth/mobile/challenge");return new Challenge(o.getString("clientId"),o.getString("nonce"));}
    @Override public void login(String token,long center)throws Exception{post("/api/auth/mobile/google",new JSONObject().put("idToken",token).put("venueId",center));requirePlayer();}
    @Override public void developmentLogin(String email,long center)throws Exception{post("/api/auth/dev-login",new JSONObject().put("email",email).put("venueId",center).put("portal","player"));requirePlayer();}
    private volatile boolean referee,staff,manager,owner;
    private volatile long accountId;
    public long accountId(){return accountId;}
    public boolean isOwner(){return owner;}
    public boolean isManager(){return manager;}
    public boolean isStaff(){return staff;}
    public boolean isReferee(){return referee;}
    public void refereeLogin(String email,long center)throws Exception{personnelLogin(email,center,false);}
    public void personnelLogin(String email,long center,boolean asStaff)throws Exception{
        personnelLogin(email,center,asStaff?"Staff":"Referee");
    }
    public void personnelLogin(String email,long center,String expected)throws Exception{
        if(!Arrays.asList("Owner","Manager","Staff","Referee").contains(expected))throw new IllegalArgumentException();
        if(!com.tksport.app.BuildConfig.DEBUG)throw new IllegalStateException();
        post("/api/auth/dev-login",new JSONObject().put("email",email).put("venueId",center>0?center:JSONObject.NULL).put("portal","staff"));
        JSONObject account=mobileAccount();
        if(!expected.equalsIgnoreCase(account.optString("role"))){
            api.clear();owner=staff=manager=referee=false;
            throw new Exception("Vui lòng dùng tài khoản "+expected+".");
        }
    }
    private JSONObject requirePlayer()throws Exception{
        JSONObject me=mobileAccount();
        if(referee||staff||manager||owner)throw new Exception("Vui lòng dùng tài khoản người chơi.");
        return me;
    }
    public JSONObject mobileAccount()throws Exception{
        JSONObject me=get("/api/auth/me");
        accountId=me.optLong("id");
        referee="Referee".equalsIgnoreCase(me.optString("role"));
        staff="Staff".equalsIgnoreCase(me.optString("role"));
        manager="Manager".equalsIgnoreCase(me.optString("role"));
        owner="Owner".equalsIgnoreCase(me.optString("role"));
        if(!owner&&!manager&&!staff&&!referee&&!"Player".equalsIgnoreCase(me.optString("role"))){api.clear();throw new Exception("Ứng dụng hỗ trợ Player, Referee, Staff, Manager và Owner.");}if(me.optBoolean("centerRequired")){api.clear();throw new Exception("Vui lòng chọn cơ sở.");}return me;}
    public boolean selectOwnerCenter(long id)throws Exception{
        if(!owner||id<0)throw new IllegalStateException("Cần tài khoản chủ sân.");
        JSONObject result=post("/api/auth/center",new JSONObject().put("venueId",id==0?JSONObject.NULL:id));
        if(!result.has("selectedVenueId")||result.optLong("selectedVenueId",0)!=id)
            throw new IllegalStateException("Không thể đổi cơ sở. Hãy tải lại.");
        return true;
    }
    @Override public boolean selectCenter(long id) throws Exception {
        return post("/api/auth/center",new JSONObject().put("venueId",id)).getLong("selectedVenueId")==id;
    }
    @Override public Home home()throws Exception {
        JSONObject me=requirePlayer();
        String centerName="";long selected=me.optLong("selectedVenueId");
        for(Center center:centers())if(center.id==selected)centerName=center.name;
        List<Card> sessions=new ArrayList<>(),products=new ArrayList<>();
        JSONObject notifications=null;
        java.text.SimpleDateFormat date=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);
        date.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        java.util.Calendar end=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));end.add(java.util.Calendar.DAY_OF_YEAR,14);
        Set<String> failures=new HashSet<>();
        JSONArray rows;
        try {
        rows=new JSONArray(api.request("GET","/api/sessions?sessionType=Social&fromDate="+date.format(new Date())+"&toDate="+date.format(end.getTime()),null,null));
        for(int i=0;i<rows.length();i++){JSONObject o=rows.getJSONObject(i);sessions.add(sessionCard(o));}
        } catch(Exception error) { sectionFailed(error,failures,"sessions",sessions); }
        try {
        rows=new JSONArray(api.request("GET","/api/v1/store/products",null,null));
        for(int i=0;i<rows.length();i++){JSONObject o=rows.getJSONObject(i);products.add(new Card(o.getLong("productId"),str(o,"name"),str(o,"category"),str(o,"sku"),o.optLong("unitPriceVnd"),o.optInt("quantityOnHand"),"",false));}
        } catch(Exception error) { sectionFailed(error,failures,"products",products); }
        try {
        notifications=get("/api/notifications"); } catch(Exception error) { sectionFailed(error,failures,"notifications",new ArrayList<>()); }
        String upcoming;
        try { upcoming=upcoming(new JSONArray(api.request("GET","/api/v1/commerce/payment/tickets",null,null))); }
        catch (Exception failure) {
            if(failure instanceof com.tksport.app.domain.repository.ApiException && ((com.tksport.app.domain.repository.ApiException)failure).status==401) throw failure;
            upcoming="Chưa tải được lịch. Nhấn để xem vé.";
        }
        return new Home(sessions,products,notifications,profile(),centerName,upcoming,failures);
    }

    private void sectionFailed(Exception error,Set<String> failures,String name,List<Card> rows) throws Exception {
        if(error instanceof com.tksport.app.domain.repository.ApiException &&
                ((com.tksport.app.domain.repository.ApiException)error).status==401) throw error;
        rows.clear();
        failures.add(name);
    }

    @Override public Profile profile() throws Exception { return parseProfile(get("/api/profile/me")); }

    @Override public byte[] avatar(String path) throws Exception { return api.avatar(path); }

    @Override public Profile updateProfile(Profile profile) throws Exception {
        JSONObject body = new JSONObject()
            .put("fullName", profile.name.trim())
            .put("dateOfBirth", profile.dob.isEmpty() ? JSONObject.NULL : profile.dob)
            .put("gender", profile.gender.isEmpty() ? JSONObject.NULL : profile.gender)
            .put("avatarUrl", profile.avatar.isEmpty() ? JSONObject.NULL : profile.avatar)
            .put("bio", profile.bio.trim());
        return parseProfile(new JSONObject(api.request("PUT", "/api/profile/me", body, null)));
    }

    private Profile parseProfile(JSONObject p) throws JSONException {
        StringBuilder skills = new StringBuilder();
        JSONArray sports = p.optJSONArray("sportProfiles");
        if (sports != null) for (int i=0; i<sports.length(); i++) {
            JSONObject sport = sports.getJSONObject(i);
            if (skills.length()>0) skills.append("\n");
            String band = str(sport,"currentBand");
            skills.append(str(sport,"sportName")).append(" · ").append(band.isEmpty() ? "Chưa xếp hạng" : band);
            if (!sport.isNull("currentScore")) skills.append(" · ").append(SkillRepository.score(sport.getInt("currentScore")));
        }
        return new Profile(p.getString("fullName"), str(p,"email"), str(p,"role"), str(p,"dateOfBirth"),
                str(p,"gender"), str(p,"avatarUrl"), str(p,"bio"), skills.toString());
    }
    @Override public byte[] productImage(long id) throws Exception { return api.image(id); }
    @Override public void markRead(long id)throws Exception{api.request("POST","/api/notifications/"+id+"/read",null,null);}
    public static String upcoming(JSONArray tickets) throws JSONException {
        java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.ROOT);
        fmt.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
        String now=fmt.format(new Date()), first=null, label="";
        for(int i=0;i<tickets.length();i++) {
            JSONObject t=tickets.getJSONObject(i);
            String time=str(t,"sessionDate")+" "+str(t,"startTime");
            if(!t.optBoolean("valid")||time.length()<16||time.compareTo(now)<=0||first!=null&&time.compareTo(first)>=0) continue;
            first=time;
            label=str(t,"sportName")+" · "+str(t,"courtName")+"\n"+DisplayTime.date(str(t,"sessionDate"))+" "+DisplayTime.hour(str(t,"startTime"))+" · "+str(t,"venueName");
        }
        return label;
    }

    @Override public List<Card> courts(String day) throws Exception {
        if(!day.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw new IllegalArgumentException();
        JSONArray rows=new JSONArray(api.request("GET","/api/sessions?sessionType=HourlyCourt&date="+day,null,null));
        List<Card> slots=new ArrayList<>();
        for(int i=0;i<rows.length();i++) slots.add(sessionCard(rows.getJSONObject(i)));
        slots.sort(Comparator.comparing((Card c)->c.title).thenComparing(c->c.slot.start));
        return slots;
    }

    public static long quote(List<Card> chosen) {
        if(chosen.isEmpty()||chosen.size()>12) throw new IllegalArgumentException("Chọn từ 1 đến 12 khung giờ.");
        List<Card> ordered=new ArrayList<>(chosen);
        ordered.sort(Comparator.comparing(c->c.slot.start));
        Set<Long> ids=new HashSet<>();
        Slot prev=null;
        long total=0;
        for(Card c:ordered) {
            Slot slot=c.slot;
            if(!c.reservable()||!ids.add(c.id)||slot.start.compareTo(slot.end)>=0||
                    prev!=null&&(prev.court!=slot.court||prev.sport!=slot.sport||!prev.day.equals(slot.day)||!prev.end.equals(slot.start)))
                throw new IllegalArgumentException("Chọn các giờ trống liên tiếp trên cùng sân, cùng ngày và môn.");
            total+=c.price*slot.capacity;
            prev=slot;
        }
        return total;
    }

    @Override public Payment reserve(List<Card> slots,boolean referee) throws Exception {
        quote(slots);
        JSONArray ids=new JSONArray();
        for(Card c:slots) ids.put(c.id);
        JSONObject r=post("/api/sessions/court-bookings",new JSONObject().put("sessionIds",ids).put("needsReferee",referee));
        return new Payment(r.getLong("orderId"),str(r,"orderCode"),"Pending","",r.getLong("amountVnd"),false);
    }

    @Override public String exceptionStatus(long id) throws Exception {
        JSONArray rows=new JSONArray(api.request("GET","/api/v1/skill-reviews/exceptions?sessionId="+id,null,null));
        for(int i=0;i<rows.length();i++) if(rows.getJSONObject(i).optLong("sessionId")==id) return str(rows.getJSONObject(i),"status");
        return "";
    }

    @Override public boolean requestException(long id,String reason) throws Exception {
        if(reason.trim().isEmpty()||reason.trim().length()>255) throw new IllegalArgumentException("Nhập lý do từ 1 đến 255 ký tự.");
        post("/api/v1/skill-reviews/sessions/"+id+"/exceptions",new JSONObject().put("reason",reason.trim()));
        return true;
    }

    private Card sessionCard(JSONObject o) throws JSONException {
        return new Card(o.getLong("id"),str(o,"sportName")+" · "+str(o,"courtName"),DisplayTime.date(str(o,"sessionDate"))+" · "+str(o,"timeLabel")+"\n"+str(o,"venueName"),str(o,"status"),o.optLong("priceVnd"),o.optInt("availableSlots"),str(o,"sportCode"),false,
                new Slot(o.optLong("courtId"),o.optLong("sportId"),str(o,"sessionDate"),str(o,"startTime"),
                        str(o,"endTime"),str(o,"band"),str(o,"ineligibilityReason"),o.optInt("capacity"),o.optInt("occupiedPlaces")));
    }
    @Override public SessionDetail sessionDetail(long id) throws Exception {
        JSONObject response = get("/api/sessions/" + id);
        JSONObject summary = response.getJSONObject("summary");
        JSONArray players = response.optJSONArray("publicParticipants");
        List<String> names = new ArrayList<>();
        if (players != null) for (int i = 0; i < players.length(); i++) {
            JSONObject player = players.getJSONObject(i);
            String name = str(player, "fullName");
            String band = str(player, "currentBand");
            if (!name.isEmpty()) names.add(band.isEmpty() ? name : name + " · " + band);
        }
        SessionDetail detail=new SessionDetail(sessionCard(summary), str(summary, "venueAddress"), str(summary, "band"),
                String.join("\n", names), summary.getInt("capacity"), summary.getInt("occupiedPlaces"));
        if(players!=null)for(int i=0;i<players.length();i++){
            JSONObject player=players.getJSONObject(i);
            long playerId=player.optLong("playerId");
            if(playerId>0)detail.publicPlayers.put(playerId,str(player,"fullName"));
        }
        return detail;
    }
    @Override public Payment register(long id, int quantity) throws Exception {
        if (quantity < 1 || quantity > 8) throw new IllegalArgumentException("Số vé phải từ 1 đến 8.");
        JSONObject r=post("/api/sessions/"+id+"/register",new JSONObject().put("quantity",quantity));return new Payment(r.getLong("orderId"),str(r,"orderCode"),r.optString("status","Pending"),"",r.optLong("amountVnd"),false);}
    @Override public Payment createCart(Map<Long,Integer> cart,String key)throws Exception {
        JSONArray items=new JSONArray();for(Map.Entry<Long,Integer> e:cart.entrySet())items.put(new JSONObject().put("productId",e.getKey()).put("quantity",e.getValue()));
        JSONObject r=new JSONObject(api.request("POST","/api/v1/store/orders/cart",new JSONObject().put("items",items),key));
        return new Payment(r.getLong("orderId"),str(r,"orderCode"),str(r,"status"),"",r.optLong("totalAmount"),true);
    }
    @Override public Payment payment(long id,boolean goods,boolean refresh)throws Exception {
        String base=goods?"/api/v1/commerce/my-goods-orders/":"/api/v1/commerce/payment/orders/";
        JSONObject r=refresh?post(base+id+"/refresh",null):get(base+id);
        return parsePayment(r,goods,id);
    }
    public Payment checkout(long id,boolean goods)throws Exception {
        JSONObject r=post((goods?"/api/v1/commerce/my-goods-orders/":"/api/v1/commerce/payment/orders/")+id+(goods?"/payment-instructions":"/process"),null);
        Payment snapshot=payment(id,goods,false);
        return new Payment(id,snapshot.code,snapshot.status,str(r,goods?"checkoutUrl":"paymentUrl"),snapshot.amount,goods);
    }
    private Payment parsePayment(JSONObject r,boolean goods,long id){return new Payment(id,str(r,"orderCode"),str(r,"status")+" · "+str(r,"paymentState"),str(r,goods?"checkoutUrl":"paymentUrl"),r.has("totalAmount")?r.optLong("totalAmount"):r.optLong("amountVnd"),goods);}
    @Override public List<Payment> orders(boolean goods)throws Exception {
        JSONArray rows=new JSONArray(api.request("GET",goods?"/api/v1/commerce/my-goods-orders":"/api/v1/commerce/payment/tickets",null,null));List<Payment> list=new ArrayList<>();
        for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);list.add(parsePayment(r,goods,r.optLong(goods?"id":"orderId")));}return list;
    }
    @Override public void logout()throws Exception{try{api.request("POST","/api/auth/logout",null,null);}finally{api.clear();}}
    @Override public void clearSession(){api.clear();}
}
