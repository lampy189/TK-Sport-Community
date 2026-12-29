package com.tksport.app;

import androidx.test.platform.app.InstrumentationRegistry;
import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.data.repository.*;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SkillTest {
    private static final class Fixture extends ApiClient {
        JSONObject sent;
        String endpoint;
        @Override public String request(String method,String path,JSONObject body,String key) {
            if ("POST".equals(method)) {
                sent=body;
                endpoint=path;
                return "{selectedVenueId:2}";
            }
            switch(path) {
                case "/api/skills/me": return "{profiles:[{sportId:1,sportName:'A',ratingStatus:'Rated',currentScore:95,"
                        +"ratingHistory:[{id:8,assessmentId:23,newScore:95},{id:7,assessmentId:22,newScore:55}]},"
                        +"{sportId:2,sportName:'B',ratingStatus:'Unrated'}]}";
                case "/api/v1/skill-reviews/appeals": return "[{assessmentId:23,status:'Pending'}]";
                case "/api/v1/skill/my-results?sportId=1": return "[{id:8,assessmentId:23,score:95}]";
                case "/api/v1/skill/my-results?sportId=2": return "[]";
                default: throw new AssertionError(path);
            }
        }
    }

    @Test public void onlyPublishedResultsCanBeAppealed() throws Exception {
        var sports=new SkillRepository(new Fixture()).load();
        assertFalse(sports.get(0).eligible);
        assertTrue(sports.get(1).eligible);
        assertTrue(sports.get(0).rating.contains("10/10"));
        assertEquals("Pending",sports.get(0).history.get(0).status);
        assertEquals(0,sports.get(0).history.get(1).assessment);
    }

    @Test public void mutationPayloads() throws Exception {
        Fixture api=new Fixture();
        SkillRepository repo=new SkillRepository(api);
        try { repo.survey(2,11); fail(); } catch(IllegalArgumentException expected) {}
        try { repo.appeal(23," "); fail(); } catch(IllegalArgumentException expected) {}
        assertNull(api.sent);
        repo.survey(2,7);
        assertEquals("/api/skills/me/survey",api.endpoint);
        assertEquals(7,api.sent.getInt("overallScore"));
        assertEquals(2,api.sent.getLong("sportId"));
        repo.appeal(23," abc ");
        assertEquals("/api/v1/skill-reviews/assessments/23/appeals",api.endpoint);
        assertEquals("abc",api.sent.getString("reason"));
        assertTrue(new ApiSportRepository(api).selectCenter(2));
        assertEquals("/api/auth/center",api.endpoint);
        assertEquals(2,api.sent.getLong("venueId"));
    }

    @Test public void skillLayout() {
        var instrumentation=InstrumentationRegistry.getInstrumentation();
        instrumentation.runOnMainSync(()->{
            var context=new androidx.appcompat.view.ContextThemeWrapper(instrumentation.getTargetContext(),R.style.Theme_TKSport);
            var inflater=android.view.LayoutInflater.from(context);
            var home=inflater.inflate(R.layout.activity_main,null,false);
            assertNotNull(home.findViewById(R.id.open_skills));
            assertNotNull(home.findViewById(R.id.change_center));
            var skills=inflater.inflate(R.layout.activity_skills,null,false);
            assertNotNull(skills.findViewById(R.id.skills_content));
        });
    }
}