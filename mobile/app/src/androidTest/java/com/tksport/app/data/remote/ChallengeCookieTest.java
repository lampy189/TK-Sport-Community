package com.tksport.app.data.remote;

import org.junit.Test;
import java.net.URI;
import java.util.*;
import static org.junit.Assert.*;

public class ChallengeCookieTest {
    @Test public void challengeAndCsrfUsePlainCookieValues() throws Exception {
        ApiClient client = new ApiClient();
        URI auth = URI.create("https://localhost:7207/api/auth/mobile/google");
        client.storeCookies(auth.resolve("challenge"), Collections.singletonMap("Set-Cookie",
            Collections.singletonList("TKSC.MobileChallenge=ABC123; max-age=300; path=/; samesite=strict; httponly")));
        client.storeCookies(auth.resolve("/api/auth/csrf"), Collections.singletonMap("Set-Cookie",
            Collections.singletonList("TKSC.Csrf=test; path=/; httponly")));
        String header = client.cookieHeader(auth);
        assertTrue(header, Arrays.asList(header.split("; *")).contains("TKSC.MobileChallenge=ABC123"));
        assertTrue(header, header.contains("TKSC.Csrf=test"));
        client.storeCookies(auth, Collections.singletonMap("Set-Cookie",
            Collections.singletonList("TKSC.MobileChallenge=; max-age=0; path=/")));
        assertFalse(client.cookieHeader(auth).contains("MobileChallenge"));
    }
}
