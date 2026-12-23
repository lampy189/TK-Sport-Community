package com.tksport.app.domain.model;

import org.json.JSONObject;
import java.util.*;
import java.text.SimpleDateFormat;

public final class TicketRules {
    private TicketRules() {}
    public static String field(JSONObject t,String key) {
        return t.isNull(key)?"":t.optString(key).trim();
    }
    public static String norm(JSONObject t,String key) { return field(t,key).toLowerCase(Locale.ROOT); }

    public static long time(String iso) {
        if(iso.isEmpty()) return 0;
        try {
            String value=iso.replaceFirst("\\.\\d+","").replaceFirst("Z$","+00:00");
            SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX",Locale.US);
            fmt.setLenient(false);
            return fmt.parse(value).getTime();
        } catch(Exception ignored) { return 0; }
    }

    public static long session(JSONObject t,String key) {
        String hour=field(t,key);
        if(hour.length()==5) hour+=":00";
        return time(field(t,"sessionDate")+"T"+hour+"+07:00");
    }

    public static String state(JSONObject t,long now) {
        String raw=norm(t,"status");
        if(Arrays.asList("cancelled","expired","invalidated","exchanged").contains(raw)) return raw;
        if("remaining".equals(norm(t,"ticketKind")) && !t.isNull("validUntil") && time(field(t,"validUntil"))<=now) return "completed";
        if(t.optBoolean("checkedIn")||"checkedin".equals(raw)) return "checkedin";
        if(Arrays.asList("cancelled","suspended").contains(norm(t,"sessionStatus"))) return "venue_issue";
        String order=norm(t,"orderStatus");
        if("pending".equals(order)) {
            if("review_required".equals(norm(t,"paymentStatus"))) return "review_required";
            return time(field(t,"expiresAt"))>now?"pending":"expired";
        }
        if(!"paid".equals(order)) return order;
        if(session(t,"endTime")<=now) return "completed";
        return t.optBoolean("valid")?"confirmed":"processing";
    }

    public static String checkIn(JSONObject t,long now) {
        if(!"confirmed".equals(state(t,now))||t.optBoolean("wholeCourt")||field(t,"ticketCode").isEmpty()) return "";
        return field(t,"groupCode").isEmpty()?field(t,"ticketCode"):field(t,"groupCode");
    }

    public static boolean resolve(JSONObject t,long now) {
        return state(t,now).equals("venue_issue") && t.optBoolean("canResolveIssue") &&
                norm(t,"status").equals("confirmed") && field(t,"refundStatus").isEmpty();
    }

    public static boolean cancel(JSONObject t,List<JSONObject> tickets,long now) {
        String status=state(t,now);
        if(!t.optBoolean("canManage")||t.optLong("pendingChangeId")>0||!field(t,"refundStatus").isEmpty()
                ||!Arrays.asList("pending","confirmed").contains(status)) return false;
        long start=session(t,"startTime");
        if(t.optBoolean("wholeCourt")) for(JSONObject other:tickets) {
            if(other.optLong("orderId")!=t.optLong("orderId")||"cancelled".equals(norm(other,"status"))) continue;
            if(other.optBoolean("checkedIn")||"checkedin".equals(norm(other,"status"))) return false;
            start=Math.min(start,session(other,"startTime"));
        }
        return start>now && (!status.equals("confirmed")||start-now>=12*3600000L);
    }
}
