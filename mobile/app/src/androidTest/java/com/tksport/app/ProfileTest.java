package com.tksport.app;

import com.tksport.app.data.remote.ApiClient;
import com.tksport.app.data.repository.ApiSportRepository;
import com.tksport.app.domain.model.ApiModels.Profile;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProfileTest {
    @Test public void profileReadsSkillsAndWritesOnlyEditableFields() throws Exception {
        class Fake extends ApiClient {
            JSONObject sent;
            @Override public String request(String method,String path,JSONObject body,String key) throws Exception {
                assertEquals("/api/profile/me",path);
                if ("GET".equals(method)) return "{fullName:'Lan',email:'a@example.com',role:'Player',"
                        + "avatarUrl:'/api/profile/avatars/test.jpg',gender:'Female',dateOfBirth:'2000-01-01',"
                        + "sportProfiles:[{sportName:'Tennis',currentScore:0}]}";
                assertEquals("PUT",method);
                sent = body;
                return body.toString();
            }
        }
        Fake api = new Fake();
        ApiSportRepository repo = new ApiSportRepository(api);
        Profile p = repo.profile();
        assertTrue(p.skills.contains("Tennis"));
        assertTrue(p.skills.contains("1/10"));
        repo.updateProfile(p);
        assertEquals("/api/profile/avatars/test.jpg",api.sent.getString("avatarUrl"));
        assertEquals("Female",api.sent.getString("gender"));
        assertEquals("2000-01-01",api.sent.getString("dateOfBirth"));
        Profile result = repo.updateProfile(new Profile(" Mai ",p.email,p.role,"","","","",p.skills));
        assertEquals(5,api.sent.length());
        for (String key : new String[]{"gender","dateOfBirth","avatarUrl"}) {
            assertTrue(api.sent.has(key));
            assertTrue(api.sent.isNull(key));
        }
        assertEquals("",api.sent.getString("bio"));
        assertEquals("Mai",result.name);
    }
}