package com.smartfinance.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.smartfinance.support.TestDatabaseGuard;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.Filter;

/**
 * Full-stack tests: real controllers, real security filter chain, real JWTs, real MySQL test schema.
 * Each test is rolled back, so no users are left behind.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestDatabaseGuard.class)
@Transactional
class AuthAndTokenSecurityTest {

    private static final String PASSWORD = "Passw0rdTest";
    private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter securityFilterChain;

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
    }

    // ---------- helpers ----------

    private static String uniqueEmail() {
        return "api-" + UUID.randomUUID() + "@example.com";
    }

    private static String registerBody(String name, String email, String password, String currency) {
        String currencyPart = currency == null ? "" : ", \"currency\": \"" + currency + "\"";
        return """
                { "name": "%s", "email": "%s", "password": "%s"%s }
                """.formatted(name, email, password, currencyPart);
    }

    private static String loginBody(String email, String password) {
        return """
                { "email": "%s", "password": "%s" }
                """.formatted(email, password);
    }

    private void register(String email) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("Test User", email, PASSWORD, null)))
                .andExpect(status().isCreated());
    }

    private String loginAndGetToken(String email) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginBody(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Matcher m = TOKEN.matcher(body);
        assertThat(m.find()).as("login response has a token").isTrue();
        return m.group(1);
    }

    private String tokenFor(String subjectEmail, Instant issuedAt, Instant expiresAt, String secret) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject(subjectEmail)
                .claim("role", "USER")
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    // ---------- public endpoints ----------

    @Test
    void healthAndCurrenciesNeedNoToken() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk());
        mvc.perform(get("/api/meta/currencies")).andExpect(status().isOk());
    }

    // ---------- register ----------

    @Test
    void registerReturns201AndNeverTheRawPasswordOrHash() throws Exception {
        String email = uniqueEmail();
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("Asha", email, PASSWORD, null)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.name").value("Asha"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain(PASSWORD).doesNotContainIgnoringCase("password");
    }

    @Test
    void registerStoresABcryptHashNotThePassword() throws Exception {
        String email = uniqueEmail();
        register(email);
        String stored = jdbc.queryForObject("select password_hash from users where email = ?", String.class, email);
        assertThat(stored).isNotEqualTo(PASSWORD).startsWith("$2");
    }

    @Test
    void registerWithACurrencyStoresItInUpperCase() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("Asha", uniqueEmail(), PASSWORD, "usd")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.currency").value("USD"));
    }

    @Test
    void registerWithAnUnsupportedCurrencyIs400() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("Asha", uniqueEmail(), PASSWORD, "XYZ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Unsupported currency")));
    }

    @Test
    void registerWithTheSameEmailTwiceIs409() throws Exception {
        String email = uniqueEmail();
        register(email);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("Again", email, PASSWORD, null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("An account with this email already exists"));
    }

    @Test
    void emailIsCaseInsensitive() throws Exception {
        String lower = uniqueEmail();
        register(lower);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("Again", lower.toUpperCase(), PASSWORD, null)))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidEmailIs400WithAFieldError() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("Asha", "not-an-email", PASSWORD, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors.email").value("Email format is invalid"));
    }

    @Test
    void passwordWithoutADigitIs400() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("Asha", uniqueEmail(), "abcdefgh", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password")
                        .value("Password must contain at least one letter and one digit"));
    }

    @Test
    void tooShortPasswordIs400() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("Asha", uniqueEmail(), "ab1", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").value("Password must be 8 to 72 characters"));
    }

    @Test
    void missingNameIs400() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("", uniqueEmail(), PASSWORD, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").value("Name is required"));
    }

    @Test
    void malformedJsonIs400() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("{ not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed or missing JSON request body"));
    }

    @Test
    void errorBodyHasTheStandardShape() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(registerBody("", "bad", "x", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").exists())
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.path").value("/api/auth/register"))
                .andExpect(jsonPath("$.fieldErrors").exists());
    }

    // ---------- login ----------

    @Test
    void loginReturnsABearerTokenAndTheUser() throws Exception {
        String email = uniqueEmail();
        register(email);
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginBody(email, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(3600))
                .andExpect(jsonPath("$.user.email").value(email));
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSame401() throws Exception {
        String email = uniqueEmail();
        register(email);

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginBody(email, "WrongPass123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginBody(uniqueEmail(), PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void loginIsNotCaseSensitiveOnTheEmail() throws Exception {
        String email = uniqueEmail();
        register(email);
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(loginBody(email.toUpperCase(), PASSWORD)))
                .andExpect(status().isOk());
    }

    // ---------- /me ----------

    @Test
    void meReturnsTheLoggedInUser() throws Exception {
        String email = uniqueEmail();
        register(email);
        String token = loginAndGetToken(email);

        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void updateMeChangesNameAndCurrencyOnly() throws Exception {
        String email = uniqueEmail();
        register(email);
        String token = loginAndGetToken(email);

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/auth/me")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"name\": \"New Name\", \"currency\": \"GBP\" }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New Name"))
                .andExpect(jsonPath("$.currency").value("GBP"))
                .andExpect(jsonPath("$.email").value(email));
    }

    // ---------- token security ----------

    @Test
    void noTokenIs401WithTheStandardBody() throws Exception {
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.path").value("/api/auth/me"));
    }

    @Test
    void everyProtectedAreaRejectsARequestWithoutAToken() throws Exception {
        for (String path : new String[] {"/api/transactions", "/api/categories", "/api/bank-statements",
                "/api/finance/overview", "/api/finance/monthly-summary", "/api/finance/category-summary",
                "/api/finance/insights", "/api/budgets"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void aGarbageTokenIs401() throws Exception {
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer("not.a.jwt")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aHeaderWithoutTheBearerPrefixIs401() throws Exception {
        String email = uniqueEmail();
        register(email);
        String token = loginAndGetToken(email);
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aTamperedSignatureIs401() throws Exception {
        String email = uniqueEmail();
        register(email);
        String token = loginAndGetToken(email);

        String[] parts = token.split("\\.");
        char first = parts[2].charAt(0);
        String changed = (first == 'A' ? 'B' : 'A') + parts[2].substring(1);
        String tampered = parts[0] + "." + parts[1] + "." + changed;

        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(tampered)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aTokenSignedWithAnotherSecretIs401() throws Exception {
        String email = uniqueEmail();
        register(email);
        String forged = tokenFor(email, Instant.now(), Instant.now().plusSeconds(600),
                "another-secret-another-secret-0123456789");

        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(forged)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anExpiredTokenIs401ButTheSameTokenBeforeExpiryWorks() throws Exception {
        String email = uniqueEmail();
        register(email);

        // control: a valid token for the same user is accepted, so the 401 below is really about expiry
        String valid = tokenFor(email, Instant.now(), Instant.now().plusSeconds(600), jwtSecret);
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(valid)))
                .andExpect(status().isOk());

        String expired = tokenFor(email, Instant.now().minusSeconds(7200), Instant.now().minusSeconds(3600), jwtSecret);
        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(expired)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void theTokenOfADeletedUserStopsWorking() throws Exception {
        String email = uniqueEmail();
        register(email);
        String token = loginAndGetToken(email);

        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk());

        jdbc.update("delete from users where email = ?", email);

        mvc.perform(get("/api/auth/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutReturns204() throws Exception {
        String email = uniqueEmail();
        register(email);
        String token = loginAndGetToken(email);
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNoContent());
    }
}