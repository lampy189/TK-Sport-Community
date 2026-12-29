package com.tksport.app.domain.model;
import java.util.List;
public final class ApiModels {
    private ApiModels() {}
    public static final class Center {
        public final long id; public final String name;
        public Center(long id, String name) { this.id=id; this.name=name; }
        @Override public String toString() { return name; }
    }
    public static final class Challenge {
        public final String clientId, nonce;
        public Challenge(String clientId,String nonce) {this.clientId=clientId;this.nonce=nonce;}
    }
    public static final class Slot {
        public final long court,sport;
        public final String day,start,end,band,reason;
        public final int capacity,occupied;
        public Slot(long court,long sport,String day,String start,String end,String band,String reason,int capacity,int occupied) {
            this.court=court;this.sport=sport;this.day=day;this.start=start;this.end=end;
            this.band=band;this.reason=reason;this.capacity=capacity;this.occupied=occupied;
        }
        public boolean future() {
            java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.ROOT);
            fmt.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
            return (day+" "+start).compareTo(fmt.format(new java.util.Date()))>0;
        }
    }
    public static final class Card {
        public final Slot slot;
        public boolean open() {
            return ("Open".equalsIgnoreCase(status)||"Published".equalsIgnoreCase(status)) && available>0 && (slot==null||slot.future());
        }
        public boolean reservable() {
            return slot!=null && open() && price>0 && slot.occupied==0 && slot.capacity>0 && slot.capacity<=8;
        }
        public final long id, price; public final String title, detail, status, sport; public final int available; public final boolean read;
        public Card(long id,String title,String detail,String status,long price,int available,String sport,boolean read) {
            this(id,title,detail,status,price,available,sport,read,null);
        }
        public Card(long id,String title,String detail,String status,long price,int available,String sport,boolean read,Slot slot) {
            this.slot=slot;
            this.id=id;this.title=title;this.detail=detail;this.status=status;this.price=price;this.available=available;this.sport=sport;this.read=read;
        }
    }
    public static final class SessionDetail {
        public final Card session;
        public final java.util.Map<Long,String> publicPlayers=new java.util.LinkedHashMap<>();
        public final String address, band, participants;
        public final int capacity, occupied;
        public SessionDetail(Card session, String address, String band, String participants, int capacity, int occupied) {
            this.session = session;
            this.address = address;
            this.band = band;
            this.participants = participants;
            this.capacity = capacity;
            this.occupied = occupied;
        }
        public int maxTickets() {
            if (!session.open()) return 0;
            return Math.max(0, Math.min(session.available, Math.min(capacity, 8) - occupied));
        }
    }
    public static final class Profile {
        public final String name, email, role, dob, gender, avatar, bio, skills;
        public Profile(String name, String email, String role, String dob, String gender,
                       String avatar, String bio, String skills) {
            this.name=name; this.email=email; this.role=role; this.dob=dob;
            this.gender=gender; this.avatar=avatar; this.bio=bio; this.skills=skills;
        }
    }
    public static final class Payment {
        public final long id; public final String code,status,url; public final long amount; public final boolean goods;
        public Payment(long id,String code,String status,String url,long amount,boolean goods){this.id=id;this.code=code;this.status=status;this.url=url;this.amount=amount;this.goods=goods;}
        public boolean canPay() {
            boolean payable=false;
            for(String part:status.toLowerCase(java.util.Locale.ROOT).split(" · ")) {
                String value=part.trim();
                if(java.util.Arrays.asList("paid","cancelled","canceled","expired","refunded","completed").contains(value))return false;
                payable |= java.util.Arrays.asList("cart","pending","unpaid").contains(value);
            }
            return payable;
        }
    }
    public static final class Home {
        public final java.util.Set<String> failures;
        public final String upcoming;
        public final List<Card> sessions,products; public final org.json.JSONObject notifications; public final Profile profile; public final String centerName;
        public Home(List<Card>s,List<Card>p,org.json.JSONObject n,Profile profile,String centerName){this(s,p,n,profile,centerName,"",java.util.Collections.emptySet());}
        public Home(List<Card>s,List<Card>p,org.json.JSONObject n,Profile profile,String centerName,String upcoming,java.util.Set<String> failures){this.failures=failures;this.upcoming=upcoming;sessions=s;products=p;notifications=n;this.profile=profile;this.centerName=centerName;}
    }
}
