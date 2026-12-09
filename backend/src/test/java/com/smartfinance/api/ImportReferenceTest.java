package com.smartfinance.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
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
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;
import com.smartfinance.support.TestDatabaseGuard;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.servlet.Filter;

/** The three sample statements must produce exactly the reference figures through the real API. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestDatabaseGuard.class)
@Transactional
class ImportReferenceTest {

    private static final String PASSWORD = "Passw0rdTest";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter securityFilterChain;

    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mvc;
    private String token;
    private long userId;

    @PersistenceContext
    private EntityManager entityManager;

    private void clearSession() {
        entityManager.flush();
        entityManager.clear();
    }
    
    @BeforeEach
    void setUp() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityFilterChain).build();
        String email = "imp-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{ \"name\": \"Imp\", \"email\": \"%s\", \"password\": \"%s\" }".formatted(email, PASSWORD)))
                .andExpect(status().isCreated());
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{ \"email\": \"%s\", \"password\": \"%s\" }".formatted(email, PASSWORD)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        token = JsonPath.read(body, "$.token");
        userId = jdbc.queryForObject("select id from users where email = ?", Long.class, email);
    }

    // ---------- helpers ----------

    private static MockMultipartFile sample(String name) throws Exception {
        Path path = Path.of("..", "sample-data", name);
        if (!Files.exists(path)) {
            path = Path.of("sample-data", name);
        }
        assertThat(Files.exists(path)).as("sample file found at " + path.toAbsolutePath()).isTrue();
        return new MockMultipartFile("files", name, "text/csv", Files.readAllBytes(path));
    }

    private String upload(int expectedStatus, String... names) throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/bank-statements/upload");
        for (String name : names) {
            request.file(sample(name));
        }
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
    }

    private String uploadThreeMonths() throws Exception {
        return upload(201, "statement-2026-01.csv", "statement-2026-02.csv", "statement-2026-03.csv");
    }

    private String getJson(String url) throws Exception {
        return mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static void assertMoney(String json, String path, String expected) {
        Object value = JsonPath.read(json, path);
        assertThat(new BigDecimal(String.valueOf(value))).as(path).isEqualByComparingTo(expected);
    }

    private int transactionCount() {
        return jdbc.queryForObject("select count(*) from transactions where user_id = ?", Integer.class, userId);
    }

    // ---------- import ----------

    @Test
    void threeMonthlyFilesImport37Transactions() throws Exception {
        String report = uploadThreeMonths();
        assertThat((Integer) JsonPath.read(report, "$.filesImported")).isEqualTo(3);
        assertThat((Integer) JsonPath.read(report, "$.transactionsImported")).isEqualTo(37);
        assertThat((Integer) JsonPath.read(report, "$.monthsImported")).isEqualTo(3);
        assertThat((Integer) JsonPath.read(report, "$.duplicatesSkipped")).isZero();
        assertThat((Integer) JsonPath.read(report, "$.invalidRows")).isZero();
        assertThat(transactionCount()).isEqualTo(37);
    }

    @Test
    void importedRowsAreMarkedAsBankStatement() throws Exception {
        uploadThreeMonths();
        Integer other = jdbc.queryForObject(
                "select count(*) from transactions where user_id = ? and source <> 'BANK_STATEMENT'",
                Integer.class, userId);
        assertThat(other).isZero();
    }

    // ---------- the reference table, month by month ----------

    @Test
    void monthlySummaryMatchesTheReferenceTable() throws Exception {
        uploadThreeMonths();
        String json = getJson("/api/finance/monthly-summary");

        assertThat((Integer) JsonPath.read(json, "$.months.length()")).isEqualTo(3);

        // January 2026
        assertMoney(json, "$.months[0].totalIncome", "50000.00");
        assertMoney(json, "$.months[0].totalExpense", "32000.00");
        assertMoney(json, "$.months[0].savings", "18000.00");
        assertMoney(json, "$.months[0].openingBalance", "20000.00");
        assertMoney(json, "$.months[0].closingBalance", "38000.00");
        assertThat((Integer) JsonPath.read(json, "$.months[0].transactionCount")).isEqualTo(13);

        // February 2026
        assertMoney(json, "$.months[1].totalIncome", "55000.00");
        assertMoney(json, "$.months[1].totalExpense", "35000.00");
        assertMoney(json, "$.months[1].savings", "20000.00");
        assertMoney(json, "$.months[1].openingBalance", "38000.00");
        assertMoney(json, "$.months[1].closingBalance", "58000.00");
        assertThat((Integer) JsonPath.read(json, "$.months[1].transactionCount")).isEqualTo(12);

        // March 2026
        assertMoney(json, "$.months[2].totalIncome", "52000.00");
        assertMoney(json, "$.months[2].totalExpense", "31000.00");
        assertMoney(json, "$.months[2].savings", "21000.00");
        assertMoney(json, "$.months[2].openingBalance", "58000.00");
        assertMoney(json, "$.months[2].closingBalance", "79000.00");
        assertThat((Integer) JsonPath.read(json, "$.months[2].transactionCount")).isEqualTo(12);
    }

    @Test
    void balancesComeFromTheStatementAndThereAreNoWarnings() throws Exception {
        uploadThreeMonths();
        String json = getJson("/api/finance/monthly-summary");
        for (int i = 0; i < 3; i++) {
            assertThat((String) JsonPath.read(json, "$.months[" + i + "].openingBalanceSource")).isEqualTo("STATEMENT");
            assertThat((String) JsonPath.read(json, "$.months[" + i + "].closingBalanceSource")).isEqualTo("STATEMENT");
            assertThat((Integer) JsonPath.read(json, "$.months[" + i + "].warnings.length()")).isZero();
        }
    }

    @Test
    void overviewMatchesTheReferenceTotals() throws Exception {
        uploadThreeMonths();
        String json = getJson("/api/finance/overview");

        assertMoney(json, "$.totalIncome", "157000.00");
        assertMoney(json, "$.totalExpense", "98000.00");
        assertMoney(json, "$.totalSavings", "59000.00");
        assertMoney(json, "$.averageMonthlyIncome", "52333.33");
        assertMoney(json, "$.averageMonthlyExpense", "32666.67");
        assertMoney(json, "$.averageMonthlySavings", "19666.67");
        assertMoney(json, "$.closingBalance", "79000.00");
        assertThat((String) JsonPath.read(json, "$.highestSpendingMonth.label")).isEqualTo("February 2026");
        assertThat((String) JsonPath.read(json, "$.highestIncomeMonth.label")).isEqualTo("February 2026");
        assertThat((String) JsonPath.read(json, "$.savingsTrend")).isEqualTo("INCREASING");
        assertMoney(json, "$.savingsChanges[1].changeFromPrevious", "2000.00");
        assertMoney(json, "$.savingsChanges[1].changePercent", "11.11");
        assertMoney(json, "$.savingsChanges[2].changeFromPrevious", "1000.00");
        assertMoney(json, "$.savingsChanges[2].changePercent", "5.00");
    }

    @Test
    void topExpenseCategoryIsRent() throws Exception {
        uploadThreeMonths();
        String json = getJson("/api/finance/category-summary");
        assertThat((String) JsonPath.read(json, "$.expenseCategories[0].category")).isEqualTo("Rent");
        assertMoney(json, "$.expenseCategories[0].amount", "45000.00");
        assertMoney(json, "$.expenseCategories[0].percentage", "45.92");
    }

    @Test
    void januaryAloneHasRentAt4688Percent() throws Exception {
        uploadThreeMonths();
        String json = getJson("/api/finance/category-summary?from=2026-01&to=2026-01");
        assertThat((String) JsonPath.read(json, "$.expenseCategories[0].category")).isEqualTo("Rent");
        assertMoney(json, "$.expenseCategories[0].amount", "15000.00");
        assertMoney(json, "$.expenseCategories[0].percentage", "46.88");
    }

    // ---------- duplicates ----------

    @Test
    void theSameFileAgainIsAlreadyImportedAndAddsNothing() throws Exception {
        upload(201, "statement-2026-01.csv");
        int before = transactionCount();

        String second = upload(200, "statement-2026-01.csv");

        assertThat((String) JsonPath.read(second, "$.files[0].status")).isEqualTo("ALREADY_IMPORTED");
        assertThat((Integer) JsonPath.read(second, "$.filesImported")).isZero();
        assertThat(transactionCount()).isEqualTo(before);
    }

    @Test
    void importingTheThreeFilesTwiceKeepsTheTotalsUnchanged() throws Exception {
        uploadThreeMonths();
        upload(200, "statement-2026-01.csv", "statement-2026-02.csv", "statement-2026-03.csv");

        assertThat(transactionCount()).isEqualTo(37);
        assertMoney(getJson("/api/finance/overview"), "$.totalIncome", "157000.00");
    }

    // ---------- invalid rows ----------

    @Test
    void fileWithErrorsImportsTheValidRowsAndReportsTheRest() throws Exception {
        String report = upload(201, "statement-with-errors.csv");

        assertThat((Integer) JsonPath.read(report, "$.transactionsImported")).isEqualTo(3);
        assertThat((Integer) JsonPath.read(report, "$.invalidRows")).isEqualTo(6);
        assertThat((String) JsonPath.read(report, "$.files[0].status")).isEqualTo("IMPORTED_WITH_ERRORS");
        assertThat(transactionCount()).isEqualTo(3);
    }

    @Test
    void previewSavesNothing() throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/bank-statements/preview")
                .file(sample("statement-2026-01.csv"));
        String body = mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat((Integer) JsonPath.read(body, "$.files[0].validRows")).isEqualTo(13);
        assertThat(transactionCount()).isZero();
        Integer statements = jdbc.queryForObject(
                "select count(*) from bank_statements where user_id = ?", Integer.class, userId);
        assertThat(statements).isZero();
    }

    // ---------- undo ----------

    @Test
    void deletingAStatementUndoesItsImport() throws Exception {
        String report = upload(201, "statement-2026-01.csv");
        Number id = JsonPath.read(report, "$.files[0].statementId");
        assertThat(transactionCount()).isEqualTo(13);

        clearSession();
        mvc.perform(delete("/api/bank-statements/" + id.longValue())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());

        assertThat(transactionCount()).isZero();
        mvc.perform(get("/api/finance/monthly-summary").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.months.length()").value(0));
    }

    @Test
    void afterAnUndoTheSameFileCanBeImportedAgain() throws Exception {
        String first = upload(201, "statement-2026-01.csv");
        Number id = JsonPath.read(first, "$.files[0].statementId");

        clearSession();
        mvc.perform(delete("/api/bank-statements/" + id.longValue())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());

        upload(201, "statement-2026-01.csv");
        assertThat(transactionCount()).isEqualTo(13);
    }
    // ---------- a manual transaction vs. imported balances ----------

   


	@Test
    void aManualExpenseChangesSavingsButNotTheBankBalances() throws Exception {
        uploadThreeMonths();
        Number food = jdbc.queryForObject(
                "select id from categories where user_id is null and name = 'Food'", Long.class);

        mvc.perform(post("/api/transactions").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        { "transactionDate": "2026-01-15", "description": "Test coffee",
                          "amount": 100.00, "type": "DEBIT", "categoryId": %d }
                        """.formatted(food.longValue())))
                .andExpect(status().isCreated());

        String json = getJson("/api/finance/monthly-summary");
        assertMoney(json, "$.months[0].totalExpense", "32100.00");
        assertMoney(json, "$.months[0].savings", "17900.00");
        assertMoney(json, "$.months[0].openingBalance", "20000.00");
        assertMoney(json, "$.months[0].closingBalance", "38000.00");
        assertThat((Integer) JsonPath.read(json, "$.months[0].transactionCount")).isEqualTo(14);
        assertThat((Integer) JsonPath.read(json, "$.months[0].warnings.length()")).isGreaterThan(0);
    }

    @Test
    void aMissingMiddleMonthIsFlagged() throws Exception {
        upload(201, "statement-2026-01.csv", "statement-2026-03.csv");
        String json = getJson("/api/finance/monthly-summary");

        assertThat((Integer) JsonPath.read(json, "$.months.length()")).isEqualTo(3);
        assertThat((Integer) JsonPath.read(json, "$.months[1].transactionCount")).isZero();
        assertMoney(json, "$.months[1].openingBalance", "38000.00");
        assertMoney(json, "$.months[1].closingBalance", "38000.00");
        assertThat((String) JsonPath.read(json, "$.months[1].closingBalanceSource")).isEqualTo("CARRIED_FORWARD");
        // March's bank opening (58,000) differs from February's carried-forward closing (38,000)
        assertThat((Integer) JsonPath.read(json, "$.months[2].warnings.length()")).isGreaterThan(0);
    }
}