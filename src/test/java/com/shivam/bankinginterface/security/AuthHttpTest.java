package com.shivam.bankinginterface.security;

import com.shivam.bankinginterface.repository.AppUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;


/** Checks sign-in, session permissions and profile access over HTTP. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "management.server.port=-1")
@ActiveProfiles("test")
class AuthHttpTest {
    private static final String PASSWORD = "Test@12345";

    @Value("${local.server.port}") int port;
    @Autowired AppUserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;

    private final CookieManager cookies = new CookieManager();
    private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

    /** Creates test logins, including one that requires a password change. */
    @BeforeEach
    void createUsers() {
        removeUsers();
        String hash = encoder.encode(PASSWORD);
        users.insert("http-test-admin", hash, "ADMIN", null, null, false);
        users.insert("http-test-customer", hash, "CUSTOMER", 2L, null, false);
        users.insert("http-test-newbie", hash, "CUSTOMER", 3L, null, true);
    }

    /** Removes the logins created for the HTTP tests. */
    @AfterEach
    void removeUsers() {
        jdbc.update("""
                delete from app_user where username like 'http-test-%'
                """);
    }

    /** Builds a URL using the test server's assigned port. */
    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    /** Sends a GET request with the test client's session cookies. */
    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Fetches the CSRF cookie and returns its value. */
    private String xsrfToken() throws Exception {
        get("/api/auth/csrf");
        return cookies.getCookieStore().getCookies().stream()
                .filter(c -> c.getName().equals("XSRF-TOKEN")).map(HttpCookie::getValue).findFirst().orElseThrow();
    }

    /** Sends a JSON request with or without a CSRF header. */
    private HttpResponse<String> postJson(String path, String json, boolean withToken) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (withToken) {
            request.header("X-XSRF-TOKEN", xsrfToken());
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Posts the supplied credentials with a CSRF token. */
    private HttpResponse<String> login(String username, String password) throws Exception {
        return postJson("/api/auth/login", "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}", true);
    }

    /** Expects HTTP 401 when a signed-out client requests a report. */
    @Test
    void reportsNeedALogin() throws Exception {
        assertEquals(401, get("/api/reports/top-accounts").statusCode());
    }

    /** Checks the responses to an incorrect password and a missing CSRF token. */
    @Test
    void wrongPasswordAndMissingCsrfTokenAreRefused() throws Exception {
        assertEquals(401, login("http-test-admin", "wrong").statusCode());
        assertEquals(403, postJson("/api/auth/login",
                "{\"username\":\"http-test-admin\",\"password\":\"" + PASSWORD + "\"}", false).statusCode());
    }

    /** Checks that a signed-in administrator can read the top accounts report. */
    @Test
    void adminLogsInAndReadsReports() throws Exception {
        assertEquals(200, login("http-test-admin", PASSWORD).statusCode());

        assertTrue(get("/api/auth/me").body().contains("\"role\":\"ADMIN\""));
        assertEquals(200, get("/api/reports/top-accounts").statusCode());
    }

    /** Checks that customers cannot read audit or top account reports. */
    @Test
    void customerCannotOpenAggregateReports() throws Exception {
        assertEquals(200, login("http-test-customer", PASSWORD).statusCode());
        assertEquals(403, get("/api/reports/audit").statusCode());
        assertEquals(403, get("/api/reports/top-accounts").statusCode());
    }

    /** Checks that changing a temporary password unlocks customer history. */
    @Test
    void temporaryPasswordMustBeChangedFirst() throws Exception {
        assertEquals(200, login("http-test-newbie", PASSWORD).statusCode());

        HttpResponse<String> blocked = get("/api/reports/customer-history/3");
        assertEquals(403, blocked.statusCode());
        assertTrue(blocked.body().contains("PASSWORD_CHANGE_REQUIRED"));

        HttpResponse<String> changed = postJson("/api/auth/password",
                "{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"Better@6789\"}", true);
        assertEquals(200, changed.statusCode());
        assertEquals(200, get("/api/reports/customer-history/3").statusCode());
    }
    /** Expects HTTP 403 for a deposit submitted by an administrator. */
    @Test
    void adminCannotSubmitTransactions() throws Exception {
        assertEquals(200, login("http-test-admin", PASSWORD).statusCode());

        assertEquals(403, postJson("/api/transactions", """
            {
                "transactionId": "HTTP-ADMIN-DENIED",
                "type": "DEPOSIT",
                "channel": "BRANCH",
                "destinationAccount": "ACC1000002",
                "amount": 100
            }
            """, true).statusCode());
    }
    /** Expects HTTP 401 when a signed-out client requests a profile. */
    @Test
    void profileRequiresAuthentication() throws Exception {
        assertEquals(401, get("/api/me/profile").statusCode());
    }

    /** Checks that a customer profile includes its customer ID and omits password data. */
    @Test
    void customerCanReadOwnProfile() throws Exception {
        assertEquals(200,
                login("http-test-customer", PASSWORD).statusCode());

        HttpResponse<String> response = get("/api/me/profile");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"customer_id\":2"));
        assertFalse(response.body().contains("password"));
    }

    /** Checks that an administrator's profile omits customer IDs and passwords. */
    @Test
    void adminProfileContainsNoCustomerDetails() throws Exception {
        assertEquals(200,
                login("http-test-admin", PASSWORD).statusCode());

        HttpResponse<String> response = get("/api/me/profile");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"role\":\"ADMIN\""));
        assertFalse(response.body().contains("customer_id"));
        assertFalse(response.body().contains("password"));
    }

    /** Checks that a manager profile identifies its branch and omits customer IDs. */
    @Test
    void managerProfileContainsOwnBranch() throws Exception {
        users.insert("http-test-manager", encoder.encode(PASSWORD),
                "BRANCH_MANAGER", null, 1L, false);

        assertEquals(200,
                login("http-test-manager", PASSWORD).statusCode());

        HttpResponse<String> response = get("/api/me/profile");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"branch_id\":1"));
        assertFalse(response.body().contains("customer_id"));
    }
}