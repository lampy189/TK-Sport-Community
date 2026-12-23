package com.tksport.app.domain.model;

/** Only for display. API requests and comparisons retain ISO values. */
public final class DisplayTime {
    private DisplayTime(){}
    public static String date(String iso) {
        if(iso==null||iso.isEmpty())return "—";
        if(iso.length()!=10||iso.charAt(4)!='-'||iso.charAt(7)!='-')return iso;
        return iso.substring(8)+"/"+iso.substring(5,7)+"/"+iso.substring(0,4);
    }
    public static String hour(String time) {
        if(time==null||time.isEmpty())return "—";
        return time.length()>=5?time.substring(0,5):time;
    }
}