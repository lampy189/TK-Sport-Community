package com.tksport.app.data.repository;

import com.tksport.app.data.remote.ApiClient;
import org.json.*;
import java.util.*;

public final class SkillRepository {
    private final ApiClient api;
    public SkillRepository(ApiClient api) { this.api = api; }

    public static String score(int stored) {
        return stored < 0 ? "—" : Math.min(10, stored / 10 + 1) + "/10";
    }

    public static final class Result {
        public final long assessment;
        public final String title, detail, status;
        Result(long assessment,String title,String detail,String status) {
            this.assessment=assessment;
            this.title=title;
            this.detail=detail;
            this.status=status;
        }
    }

    public static final class Sport {
        public final long id;
        public final String name, rating;
        public final boolean eligible;
        public final List<Result> history = new ArrayList<>();

        Sport(JSONObject p, JSONArray published, Map<Long,String> appeals) throws JSONException {
            id = p.getLong("sportId");
            name = p.getString("sportName");
            String state = p.optString("ratingStatus");
            boolean official = published.length()>0 || Arrays.asList("Official","Rated","Confirmed").contains(state);
            boolean surveyed = "Provisional".equals(state) && !p.isNull("currentBand");
            eligible = !official && !surveyed;
            rating = (eligible ? "Chưa đánh giá" : official ? "Chính thức" : "Tạm thời")
                    + "  ·  " + score(p.optInt("currentScore",-1)) + field(p,"currentBand");
            Map<Long,JSONObject> byHistory = new LinkedHashMap<>();
            for (int i=0;i<published.length();i++) {
                JSONObject item=published.getJSONObject(i);
                byHistory.put(item.getLong("id"),item);
            }
            JSONObject latest=p.optJSONObject("latestAssessment");
            boolean included=false;
            JSONArray rows=p.optJSONArray("ratingHistory");
            if (rows!=null) for (int i=0;i<rows.length();i++) {
                JSONObject row=rows.getJSONObject(i);
                JSONObject match=byHistory.remove(row.getLong("id"));
                long key=match==null ? 0 : match.optLong("assessmentId");
                JSONObject details=row.optJSONObject("assessmentDetails");
                if(latest!=null && latest.optLong("id")>0 && latest.optLong("id")==row.optLong("assessmentId")){
                    included=true;
                    if(details==null)details=latest;
                }
                String type=match!=null ? "Chính thức" : "SelfSurvey".equals(row.optString("assessmentType")) ? "Tự đánh giá" : "Cập nhật";
                String transition=score(row.optInt("oldScore",-1))+" → "+score(row.optInt("newScore",-1));
                history.add(new Result(key,transition+field(row,"newBand"),
                        type+field(row,"sessionDate")+field(row,"courtName")+field(row,"changedByName")+assessment(details),appeals.get(key)));
            }
            if(latest!=null&&!included)
                history.add(0,new Result(0,"Đánh giá gần nhất",assessment(latest).trim(),null));
            for (JSONObject row : byHistory.values()) {
                long key=row.optLong("assessmentId");
                history.add(new Result(key,score(row.optInt("score",-1))+field(row,"band"),"Chính thức",appeals.get(key)));
            }
        }

        private static String assessment(JSONObject a) {
            if(a==null)return "";
            StringBuilder text=new StringBuilder("\n").append(a.optString("assessorName",""))
                    .append(field(a,"sessionDate")).append(field(a,"timeLabel")).append(field(a,"venueName"));
            if(!a.isNull("totalScore"))text.append("\nĐiểm: ").append(score(a.optInt("totalScore"))).append(field(a,"bandResult"));
            JSONArray parts=a.optJSONArray("scores");
            if(parts!=null)for(int i=0;i<parts.length();i++){
                JSONObject d=parts.optJSONObject(i);
                if(d!=null)text.append("\n").append(d.optString("dimensionName")).append(" (")
                    .append(d.optInt("weightPercent")).append("%): ").append(d.optInt("score")).append(field(d,"evidence"));
            }
            if(!a.isNull("comment"))text.append("\nNhận xét: ").append(a.optString("comment"));
            return text.toString();
        }

        private static String field(JSONObject row,String key) {
            return row.isNull(key)||row.optString(key).isEmpty() ? "" : " · "+row.optString(key);
        }
    }

    public List<Sport> load() throws Exception {
        JSONArray profiles=new JSONObject(api.request("GET","/api/skills/me",null,null)).getJSONArray("profiles");
        JSONArray requests=new JSONArray(api.request("GET","/api/v1/skill-reviews/appeals",null,null));
        Map<Long,String> appeals=new HashMap<>();
        for(int i=0;i<requests.length();i++) {
            JSONObject row=requests.getJSONObject(i);
            if(!row.isNull("assessmentId")) appeals.put(row.getLong("assessmentId"),row.optString("status","Pending"));
        }
        List<Sport> sports=new ArrayList<>();
        for(int i=0;i<profiles.length();i++) {
            JSONObject p=profiles.getJSONObject(i);
            JSONArray results=new JSONArray(api.request("GET","/api/v1/skill/my-results?sportId="+p.getLong("sportId"),null,null));
            sports.add(new Sport(p,results,appeals));
        }
        return sports;
    }

    public boolean survey(long sport,int value) throws Exception {
        if(value<1||value>10) throw new IllegalArgumentException("Chọn điểm từ 1 đến 10.");
        api.request("POST","/api/skills/me/survey",new JSONObject().put("sportId",sport).put("overallScore",value),null);
        return true;
    }

    public boolean appeal(long assessment,String reason) throws Exception {
        String trimmed=reason.trim();
        if(assessment<=0||trimmed.isEmpty()||trimmed.length()>2000)
            throw new IllegalArgumentException("Nhập lý do từ 1 đến 2000 ký tự.");
        api.request("POST","/api/v1/skill-reviews/assessments/"+assessment+"/appeals",new JSONObject().put("reason",trimmed),null);
        return true;
    }
}
