package com.smartfinance.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;
import com.smartfinance.support.TestDatabaseGuard;

import jakarta.servlet.Filter;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
/**
 * User B must never reach user A's data. Another user's record is reported as 404 (not 403),
 * so B cannot even learn that the record exists. Real security chain, real JWTs, real MySQL schema.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestDatabaseGuard.class)
@Transactional
class IsolationMatrixTest {

    private static final String PASSWORD = "Passw0rdTest";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter securityFilterChain;

    @Autowired
    private JdbcTemplate jdbc;
    
    @PersistenceContext
    private EntityManager entityManager;

    private MockMvc mvc;
    private String tokenA;
    private String tokenB;
    private String categoryName;
    private long customCategoryA;   // A's own EXPENSE category
    private long transactionA;
    private long budgetA;

    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
        tokenA = registerAndLogin();
        tokenB = registerAndLogin();

        // A creates: a custom category, a transaction and a budget
        categoryName = "Gym-" + UUID.randomUUID().toString().substring(0, 8);
        customCategoryA = idOf(mvc.perform(post("/api/categories").header(HttpHeaders.AUTHORIZATION, bearer(tokenA))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"name\": \"" + categoryName + "\", \"type\": \"EXPENSE\" }"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());

        transactionA = idOf(mvc.perform(post("/api/transactions").header(HttpHeaders.AUTHORIZATION, bearer(tokenA))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        { "transactionDate": "2026-01-15", "description": "A private payment",
                          "amount": 250.00, "type": "DEBIT", "categoryId": %d }
                        """.formatted(customCategoryA)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());

        budgetA = idOf(mvc.perform(post("/api/budgets").header(HttpHeaders.AUTHORIZATION, bearer(tokenA))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        { "categoryId": %d, "budgetYear": 2026, "budgetMonth": 1, "amount": 1000.00 }
                        """.formatted(customCategoryA)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    // ---------- helpers ----------

    private String registerAndLogin() throws Exception {
        String email = "iso-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{ \"name\": \"Iso\", \"email\": \"%s\", \"password\": \"%s\" }".formatted(email, PASSWORD)))
                .andExpect(status().isCreated());
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{ \"email\": \"%s\", \"password\": \"%s\" }".formatted(email, PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private static long idOf(String json) {
        Number id = JsonPath.read(json, "$.id");
        return id.longValue();
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static byte[] sampleJanuary() throws Exception {
        Path path = Path.of("..", "sample-data", "statement-2026-01.csv");
        if (!Files.exists(path)) {
            path = Path.of("sample-data", "statement-2026-01.csv");
        }
        assertThat(Files.exists(path)).as("sample file found at " + path.toAbsolutePath()).isTrue();
        return Files.readAllBytes(path);
    }

    private long uploadJanuaryAsA() throws Exception {
        MockMultipartFile file = new MockMultipartFile("files", "statement-2026-01.csv", "text/csv", sampleJanuary());
        String body = mvc.perform(multipart("/api/bank-statements/upload").file(file)
                .header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(body, "$.files[0].statementId");
        return id.longValue();
    }

    // ---------- transactions ----------

    @Test
    void bCannotReadUpdateOrDeleteAsTransaction() throws Exception {
        mvc.perform(get("/api/transactions/" + transactionA).header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());

        mvc.perform(put("/api/transactions/" + transactionA).header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        { "transactionDate": "2026-01-15", "description": "hijacked",
                          "amount": 1.00, "type": "DEBIT", "categoryId": %d }
                        """.formatted(customCategoryA)))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/transactions/" + transactionA).header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());

        // A's transaction is untouched
        mvc.perform(get("/api/transactions/" + transactionA).header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("A private payment"));
    }

    @Test
    void bTransactionListNeverContainsAsRows() throws Exception {
        mvc.perform(get("/api/transactions").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // control: the same call as A does see the row, so "0" above really is about isolation
        mvc.perform(get("/api/transactions").header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void bCannotFileATransactionUnderAsCategory() throws Exception {
        int code = mvc.perform(post("/api/transactions").header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        { "transactionDate": "2026-01-15", "description": "sneaky",
                          "amount": 5.00, "type": "DEBIT", "categoryId": %d }
                        """.formatted(customCategoryA)))
                .andReturn().getResponse().getStatus();
        assertThat(code).as("B must not be able to use A's category").isBetween(400, 499);
    }

    // ---------- categories ----------

    @Test
    void bCannotUpdateOrDeleteAsCategory() throws Exception {
        mvc.perform(put("/api/categories/" + customCategoryA).header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"name\": \"Renamed\", \"type\": \"EXPENSE\" }"))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/categories/" + customCategoryA).header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());
    }

    @Test
    void bCategoryListNeverShowsAsCustomCategory() throws Exception {
        String listB = mvc.perform(get("/api/categories").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(listB).doesNotContain(categoryName);

        String listA = mvc.perform(get("/api/categories").header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(listA).contains(categoryName);
    }

    // ---------- budgets ----------

    @Test
    void bCannotUpdateOrDeleteAsBudget() throws Exception {
        mvc.perform(put("/api/budgets/" + budgetA).header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"amount\": 1.00 }"))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/budgets/" + budgetA).header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());

        // A's budget still has its original amount
        mvc.perform(get("/api/budgets").param("year", "2026").param("month", "1")
                .header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.budgets.length()").value(1))
                .andExpect(jsonPath("$.budgets[0].budget").value(1000.0))
                .andExpect(jsonPath("$.budgets[0].spent").value(250.0));
    }

    @Test
    void bBudgetListIsEmptyAndBCannotBudgetAsCategory() throws Exception {
        mvc.perform(get("/api/budgets").param("year", "2026").param("month", "1")
                .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.budgets.length()").value(0));

        mvc.perform(post("/api/budgets").header(HttpHeaders.AUTHORIZATION, bearer(tokenB))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        { "categoryId": %d, "budgetYear": 2026, "budgetMonth": 2, "amount": 100.00 }
                        """.formatted(customCategoryA)))
                .andExpect(status().isNotFound());
    }

    // ---------- bank statements ----------

    @Test
    void bCannotReadOrDeleteAsStatementAndAsRowsSurvive() throws Exception {
        long statementA = uploadJanuaryAsA();

        mvc.perform(get("/api/bank-statements/" + statementA).header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());

        mvc.perform(delete("/api/bank-statements/" + statementA).header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/bank-statements").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        // A still has the statement, and B's failed delete removed none of A's imported rows
        mvc.perform(get("/api/bank-statements/" + statementA).header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk());
        Integer importedRows = jdbc.queryForObject(
                "select count(*) from transactions where bank_statement_id = ?", Integer.class, statementA);
        assertThat(importedRows).isGreaterThan(0);
    }

    @Test
    void theSameFileCanBeImportedByAnotherUser() throws Exception {
        uploadJanuaryAsA();
        // the "already imported" check is per user: B uploading the same file is a fresh import
        MockMultipartFile file = new MockMultipartFile("files", "statement-2026-01.csv", "text/csv", sampleJanuary());
        mvc.perform(multipart("/api/bank-statements/upload").file(file)
                .header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isCreated());
    }

    // ---------- finance ----------

    @Test
    void bFinanceEndpointsShowNothingOfAs() throws Exception {
        uploadJanuaryAsA();

        // control: A has months
        mvc.perform(get("/api/finance/monthly-summary").header(HttpHeaders.AUTHORIZATION, bearer(tokenA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.months.length()").value(org.hamcrest.Matchers.greaterThan(0)));

        mvc.perform(get("/api/finance/monthly-summary").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.months.length()").value(0));

        mvc.perform(get("/api/finance/category-summary").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expenseCategories.length()").value(0))
                .andExpect(jsonPath("$.incomeCategories.length()").value(0));

        mvc.perform(get("/api/finance/insights").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.facts.length()").value(0));

        mvc.perform(get("/api/finance/overview").header(HttpHeaders.AUTHORIZATION, bearer(tokenB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionCount").value(0));
    }
}