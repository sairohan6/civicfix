package com.civicfix.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.civicfix.IntegrationTest;
import com.civicfix.MutableClock;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@IntegrationTest
class AuthApiTest {

    private static final String COOKIE = "civicfix_refresh";
    private static final String PASSWORD = "correct horse";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MutableClock clock;

    private final String email = "user-" + UUID.randomUUID() + "@example.com";

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    @Test
    void registrationCreatesACitizenEvenIfTheClientAsksForMore() throws Exception {
        var response = postJson("/register", """
                {"email":"%s","password":"%s","fullName":"Asha","role":"SUPER_ADMIN"}
                """.formatted(email, PASSWORD));

        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(this.<String>json(response, "$.role")).isEqualTo("CITIZEN");
        assertThat(response.getContentAsString()).doesNotContain("assword");
    }

    @Test
    void storesOnlyHashes() throws Exception {
        register(email);
        String raw = login().getCookie(COOKIE).getValue();

        assertThat(jdbc.sql("select password_hash from app_user where email = ?").param(email)
                .query(String.class).single()).startsWith("{bcrypt}");
        assertThat(jdbc.sql("select token_hash from refresh_token").query(String.class).list())
                .isNotEmpty().doesNotContain(raw);
    }

    @Test
    void emailIsUniqueIgnoringCase() throws Exception {
        assertThat(register(email).getStatus()).isEqualTo(201);
        assertThat(register(email.toUpperCase()).getStatus()).isEqualTo(409);
    }

    @Test
    void simultaneousRegistrationsCreateOneAccount() throws Exception {
        List<Integer> statuses = together(8, () -> register(email).getStatus());

        assertThat(statuses).containsOnly(201, 409).containsOnlyOnce(201);
    }

    @Test
    void invalidFieldsAreReportedByName() throws Exception {
        var response = postJson("/register", """
                {"email":"nope","password":"short","fullName":" "}
                """);

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentType()).startsWith("application/problem+json");
        assertThat(this.<java.util.Map<String, String>>json(response, "$.errors"))
                .containsOnlyKeys("email", "password", "fullName");
    }

    @Test
    void passwordBeyondTheBcryptLimitIsRejectedByBytesNotCharacters() throws Exception {
        String thirtyCharsNinetyBytes = "\u20b9".repeat(30);
        var response = postJson("/register", """
                {"email":"%s","password":"%s","fullName":"Asha"}
                """.formatted(email, thirtyCharsNinetyBytes));

        assertThat(response.getStatus()).isEqualTo(400);
    }

    @Test
    void loginReturnsATokenAndALockedDownCookie() throws Exception {
        register(email);
        var response = login();

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(this.<String>json(response, "$.user.email")).isEqualTo(email);
        assertThat(this.<Integer>json(response, "$.expiresInSeconds")).isEqualTo(900);
        assertThat(response.getHeader("Set-Cookie"))
                .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth");
    }

    @Test
    void wrongPasswordUnknownEmailAndDisabledAccountLookTheSame() throws Exception {
        register(email);
        var wrong = login(email, "not the password");
        var unknown = login("missing-" + email, PASSWORD);
        jdbc.sql("update app_user set enabled = false where email = ?").param(email).update();
        var disabled = login(email, PASSWORD);

        assertThat(List.of(wrong.getStatus(), unknown.getStatus(), disabled.getStatus())).containsOnly(401);
        assertThat(wrong.getContentAsString())
                .isEqualTo(unknown.getContentAsString())
                .isEqualTo(disabled.getContentAsString());
    }

    @Test
    void oneAddressCannotCreateEndlessAccountsOrTestAListOfEmails() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(register(i + email).getStatus()).isEqualTo(201);
            assertThat(register(i + email).getStatus()).isEqualTo(409); // counts too
        }
        var blocked = register("another" + email);
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getContentAsString()).contains("new accounts from this network");
        assertThat(register(email).getStatus()).isEqualTo(429);
    }

    @Test
    void repeatedFailuresAreLimited() throws Exception {
        register(email);
        for (int i = 0; i < 5; i++) {
            assertThat(login(email, "wrong password").getStatus()).isEqualTo(401);
        }
        var blocked = login(email, PASSWORD);

        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getHeader("Retry-After")).isNotNull();
    }

    @Test
    void refreshRotatesTheToken() throws Exception {
        register(email);
        Cookie first = login().getCookie(COOKIE);
        var refreshed = refresh(first);

        assertThat(refreshed.getStatus()).isEqualTo(200);
        assertThat(refreshed.getCookie(COOKIE).getValue()).isNotEqualTo(first.getValue());
        assertThat(refresh(refreshed.getCookie(COOKIE)).getStatus()).isEqualTo(200);
    }

    @Test
    void reusingAnOldRefreshTokenEndsEverySession() throws Exception {
        register(email);
        Cookie otherDevice = login().getCookie(COOKIE);
        Cookie stolen = login().getCookie(COOKIE);
        Cookie current = refresh(stolen).getCookie(COOKIE);

        clock.advance(Duration.ofSeconds(31));
        Cookie next = refresh(current).getCookie(COOKIE);
        assertThat(refresh(stolen).getStatus()).isEqualTo(401);
        assertThat(refresh(next).getStatus()).isEqualTo(401);
        assertThat(refresh(current).getStatus()).as("swapped a moment ago, but no second chance now").isEqualTo(401);
        assertThat(refresh(otherDevice).getStatus()).isEqualTo(401);
    }

    @Test
    void simultaneousRefreshesWithOneTokenSignNobodyOut() throws Exception {
        register(email);
        Cookie otherDevice = login().getCookie(COOKIE);
        Cookie token = login().getCookie(COOKIE);

        List<Integer> statuses = together(8, () -> refresh(token).getStatus());

        assertThat(statuses).containsOnly(200);
        assertThat(refresh(otherDevice).getStatus()).isEqualTo(200);
    }

    @Test
    void aLostAnswerDoesNotSignAnyoneOut() throws Exception {
        register(email);
        Cookie otherDevice = login().getCookie(COOKIE);
        Cookie token = login().getCookie(COOKIE);
        refresh(token); // The page was reloaded before the new cookie arrived.

        clock.advance(Duration.ofSeconds(29));
        Cookie another = refresh(token).getCookie(COOKIE);
        assertThat(refresh(another).getStatus()).isEqualTo(200);
        assertThat(refresh(otherDevice).getStatus()).isEqualTo(200);
    }

    @Test
    void signingOutAlsoEndsTheSecondChance() throws Exception {
        register(email);
        Cookie old = login().getCookie(COOKIE);
        Cookie current = refresh(old).getCookie(COOKIE);
        perform(post("/api/v1/auth/logout").cookie(current));

        assertThat(refresh(old).getStatus()).isEqualTo(401);
    }

    @Test
    void refreshFailsWhenMissingUnknownExpiredOrDisabled() throws Exception {
        assertThat(perform(post("/api/v1/auth/refresh")).getStatus()).isEqualTo(401);
        assertThat(refresh(new Cookie(COOKIE, "made-up")).getStatus()).isEqualTo(401);

        register(email);
        Cookie token = login().getCookie(COOKIE);
        jdbc.sql("update app_user set enabled = false where email = ?").param(email).update();
        assertThat(refresh(token).getStatus()).isEqualTo(401);

        jdbc.sql("update app_user set enabled = true where email = ?").param(email).update();
        Cookie old = login().getCookie(COOKIE);
        clock.advance(Duration.ofDays(15));
        assertThat(refresh(old).getStatus()).isEqualTo(401);
    }

    @Test
    void logoutRevokesTheSessionAndClearsTheCookie() throws Exception {
        register(email);
        Cookie token = login().getCookie(COOKIE);
        var response = perform(post("/api/v1/auth/logout").cookie(token));

        assertThat(response.getStatus()).isEqualTo(204);
        assertThat(response.getCookie(COOKIE).getMaxAge()).isZero();
        assertThat(refresh(token).getStatus()).isEqualTo(401);
        assertThat(perform(post("/api/v1/auth/logout")).getStatus()).isEqualTo(204);
    }

    @Test
    void everythingElseNeedsAValidUnexpiredToken() throws Exception {
        register(email);
        String token = json(login(), "$.accessToken");

        var anonymous = perform(get("/api/v1/nothing-here"));
        assertThat(anonymous.getStatus()).isEqualTo(401);
        assertThat(anonymous.getContentType()).startsWith("application/problem+json");
        assertThat(getWith(token).getStatus()).isEqualTo(404);
        // Change the first character of the signature; the last one can carry unused bits.
        int signature = token.lastIndexOf('.') + 1;
        char swapped = token.charAt(signature) == 'A' ? 'B' : 'A';
        assertThat(getWith(token.substring(0, signature) + swapped + token.substring(signature + 1)).getStatus())
                .isEqualTo(401);

        clock.advance(Duration.ofMinutes(17)); // 15 minutes plus the decoder's 60 s clock-skew allowance
        assertThat(getWith(token).getStatus()).isEqualTo(401);
    }

    @Test
    void aDisabledAccountIsSignedOutAtOnce() throws Exception {
        register(email);
        var session = login();
        String token = json(session, "$.accessToken");
        assertThat(getWith(token).getStatus()).isEqualTo(404);

        jdbc.sql("update app_user set enabled = false where email = ?").param(email).update();
        assertThat(getWith(token).getStatus()).isEqualTo(401);
    }

    @Test
    void aNewPasswordEndsEveryOtherSessionButNotThisOne() throws Exception {
        register(email);
        var phone = login();
        var laptop = login();
        String laptopToken = json(laptop, "$.accessToken");

        assertThat(changePassword(laptopToken, "wrong password", "a new password").getStatus()).isEqualTo(400);
        var changed = changePassword(laptopToken, PASSWORD, "a new password");
        assertThat(changed.getStatus()).isEqualTo(200);

        assertThat(getWith(json(phone, "$.accessToken")).getStatus()).isEqualTo(401);
        assertThat(getWith(laptopToken).getStatus()).isEqualTo(401);
        // The phone still sends its old cookie. That is not a thief, so the laptop stays signed in.
        assertThat(refresh(phone.getCookie(COOKIE)).getStatus()).isEqualTo(401);
        assertThat(getWith(json(changed, "$.accessToken")).getStatus()).isEqualTo(404);
        assertThat(refresh(changed.getCookie(COOKIE)).getStatus()).isEqualTo(200);
        assertThat(login().getStatus()).isEqualTo(401);
        assertThat(login(email, "a new password").getStatus()).isEqualTo(200);
    }

    @Test
    void guessingTheCurrentPasswordIsLimited() throws Exception {
        register(email);
        String token = json(login(), "$.accessToken");
        for (int i = 0; i < 5; i++) {
            assertThat(changePassword(token, "wrong password", "a new password").getStatus()).isEqualTo(400);
        }
        assertThat(changePassword(token, PASSWORD, "a new password").getStatus()).isEqualTo(429);
    }

    @Test
    void theNameCanBeChanged() throws Exception {
        register(email);
        String token = json(login(), "$.accessToken");
        var renamed = perform(post("/api/v1/account/name").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"  Asha Rao \"}"));
        assertThat(this.<String>json(renamed, "$.fullName")).isEqualTo("Asha Rao");
        assertThat(this.<String>json(login(), "$.user.fullName")).isEqualTo("Asha Rao");
        assertThat(perform(post("/api/v1/account/name")).getStatus()).isEqualTo(401);
    }

    private MockHttpServletResponse changePassword(String token, String current, String replacement) throws Exception {
        return perform(post("/api/v1/account/password").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, replacement)));
    }

    @Test
    void healthIsPublic() throws Exception {
        assertThat(perform(get("/actuator/health")).getStatus()).isEqualTo(200);
    }

    private MockHttpServletResponse register(String address) throws Exception {
        return postJson("/register", """
                {"email":"%s","password":"%s","fullName":"Asha"}
                """.formatted(address, PASSWORD));
    }

    private MockHttpServletResponse login() throws Exception {
        return login(email, PASSWORD);
    }

    private MockHttpServletResponse login(String address, String password) throws Exception {
        return postJson("/login", """
                {"email":"%s","password":"%s"}
                """.formatted(address, password));
    }

    private MockHttpServletResponse refresh(Cookie cookie) throws Exception {
        return perform(post("/api/v1/auth/refresh").cookie(cookie));
    }

    private MockHttpServletResponse getWith(String token) throws Exception {
        return perform(get("/api/v1/nothing-here").header("Authorization", "Bearer " + token));
    }

    private MockHttpServletResponse postJson(String path, String body) throws Exception {
        return perform(post("/api/v1/auth" + path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) throws Exception {
        // Every test gets its own address, so one test's failed logins never throttle another.
        String ip = "test-" + email;
        return mvc.perform(request.with(r -> {
            r.setRemoteAddr(ip);
            return r;
        })).andReturn().getResponse();
    }

    private <T> T json(MockHttpServletResponse response, String path) throws Exception {
        return JsonPath.read(response.getContentAsString(), path);
    }

    /** Runs the same call on several threads, released at the same moment. */
    private static <T> List<T> together(int threads, Callable<T> call) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(threads);
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            var futures = java.util.stream.Stream.generate(() -> pool.submit(() -> {
                barrier.await();
                return call.call();
            })).limit(threads).toList();
            List<T> results = new java.util.ArrayList<>();
            for (var future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }
}
