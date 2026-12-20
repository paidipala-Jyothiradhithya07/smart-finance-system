package com.smartfinance.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.smartfinance.support.TestDatabaseGuard;

/**
 * Proves the database itself enforces the rules (CHECK, UNIQUE, FOREIGN KEY, CASCADE).
 * Every test is rolled back, so the test schema stays clean.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestDatabaseGuard.class)
@Transactional
class SchemaConstraintsTest {

    @Autowired
    private JdbcTemplate jdbc;

    // ---------- helpers ----------

    private Long insertUser() {
        String email = "t-" + UUID.randomUUID() + "@example.com";
        jdbc.update("insert into users (name, email, password_hash, role, currency, created_at, updated_at) "
                + "values ('Test', ?, 'x', 'USER', 'INR', now(6), now(6))", email);
        return jdbc.queryForObject("select id from users where email = ?", Long.class, email);
    }

    private Long systemCategory(String name) {
        return jdbc.queryForObject(
                "select id from categories where user_id is null and name = ?", Long.class, name);
    }

    private Long insertCustomCategory(Long userId, String name, String type) {
        jdbc.update("insert into categories (user_id, name, type, created_at) values (?, ?, ?, now(6))",
                userId, name, type);
        return jdbc.queryForObject(
                "select id from categories where user_id = ? and name = ?", Long.class, userId, name);
    }

    private Long insertStatement(Long userId, String fileHash) {
        jdbc.update("insert into bank_statements (user_id, file_name, file_hash, total_rows, imported_count, "
                + "duplicate_count, invalid_count, period_start, period_end, status, uploaded_at) "
                + "values (?, 'a.csv', ?, 1, 1, 0, 0, '2026-01-01', '2026-01-31', 'COMPLETED', now(6))",
                userId, fileHash);
        return jdbc.queryForObject(
                "select id from bank_statements where user_id = ? and file_hash = ?", Long.class, userId, fileHash);
    }

    private void insertTx(Long userId, Long statementId, Long categoryId,
                          String amount, String type, String source, String dedupHash) {
        jdbc.update("insert into transactions (user_id, bank_statement_id, category_id, transaction_date, "
                + "description, amount, type, source, row_sequence, dedup_hash, created_at, updated_at) "
                + "values (?, ?, ?, '2026-01-15', 'test', ?, ?, ?, 1, ?, now(6), now(6))",
                userId, statementId, categoryId, new java.math.BigDecimal(amount), type, source, dedupHash);
    }

    private void insertBudget(Long userId, Long categoryId, int year, int month, String amount) {
        jdbc.update("insert into budgets (user_id, category_id, budget_year, budget_month, amount, "
                + "created_at, updated_at) values (?, ?, ?, ?, ?, now(6), now(6))",
                userId, categoryId, year, month, new java.math.BigDecimal(amount));
    }

    private int countTx(Long userId) {
        return jdbc.queryForObject("select count(*) from transactions where user_id = ?", Integer.class, userId);
    }

    // ---------- CHECK constraints ----------

    @Test
    void validTransactionIsAccepted() {
        Long user = insertUser();
        insertTx(user, null, systemCategory("Food"), "100.00", "DEBIT", "MANUAL", null);
        assertThat(countTx(user)).isEqualTo(1);
    }

    @Test
    void zeroAmountIsRejected() {
        Long user = insertUser();
        Long food = systemCategory("Food");
        assertThatThrownBy(() -> insertTx(user, null, food, "0.00", "DEBIT", "MANUAL", null))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void negativeAmountIsRejected() {
        Long user = insertUser();
        Long food = systemCategory("Food");
        assertThatThrownBy(() -> insertTx(user, null, food, "-5.00", "DEBIT", "MANUAL", null))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void unknownTypeIsRejected() {
        Long user = insertUser();
        Long food = systemCategory("Food");
        assertThatThrownBy(() -> insertTx(user, null, food, "10.00", "REFUND", "MANUAL", null))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void unknownSourceIsRejected() {
        Long user = insertUser();
        Long food = systemCategory("Food");
        assertThatThrownBy(() -> insertTx(user, null, food, "10.00", "DEBIT", "ROBOT", null))
                .isInstanceOf(DataAccessException.class);
    }

    // ---------- duplicate protection ----------

    @Test
    void sameFingerprintTwiceForOneUserIsRejected() {
        Long user = insertUser();
        Long food = systemCategory("Food");
        insertTx(user, null, food, "10.00", "DEBIT", "MANUAL", "hash-1");
        assertThatThrownBy(() -> insertTx(user, null, food, "10.00", "DEBIT", "MANUAL", "hash-1"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void sameFingerprintForTwoDifferentUsersIsAllowed() {
        Long a = insertUser();
        Long b = insertUser();
        Long food = systemCategory("Food");
        insertTx(a, null, food, "10.00", "DEBIT", "MANUAL", "hash-1");
        insertTx(b, null, food, "10.00", "DEBIT", "MANUAL", "hash-1");
        assertThat(countTx(a)).isEqualTo(1);
        assertThat(countTx(b)).isEqualTo(1);
    }

    @Test
    void manualRowsWithNoFingerprintCanRepeat() {
        Long user = insertUser();
        Long food = systemCategory("Food");
        insertTx(user, null, food, "10.00", "DEBIT", "MANUAL", null);
        insertTx(user, null, food, "10.00", "DEBIT", "MANUAL", null);
        assertThat(countTx(user)).isEqualTo(2);
    }

    @Test
    void sameStatementFileTwiceForOneUserIsRejected() {
        Long user = insertUser();
        insertStatement(user, "file-hash-1");
        assertThatThrownBy(() -> insertStatement(user, "file-hash-1"))
                .isInstanceOf(DataAccessException.class);
    }

    // ---------- cascade and restrict ----------

    @Test
    void deletingAStatementDeletesItsTransactions() {
        Long user = insertUser();
        Long food = systemCategory("Food");
        Long statement = insertStatement(user, "file-hash-2");
        insertTx(user, statement, food, "10.00", "DEBIT", "BANK_STATEMENT", "h-a");
        insertTx(user, statement, food, "20.00", "DEBIT", "BANK_STATEMENT", "h-b");
        insertTx(user, null, food, "30.00", "DEBIT", "MANUAL", null);

        jdbc.update("delete from bank_statements where id = ?", statement);

        // the two imported rows are gone, the manual row stays (this is how "undo import" works)
        assertThat(countTx(user)).isEqualTo(1);
    }

    @Test
    void deletingAUserDeletesTheirData() {
        Long user = insertUser();
        Long food = systemCategory("Food");
        insertTx(user, null, food, "10.00", "DEBIT", "MANUAL", null);
        insertBudget(user, food, 2026, 1, "500.00");

        jdbc.update("delete from users where id = ?", user);

        assertThat(countTx(user)).isZero();
        assertThat(jdbc.queryForObject(
                "select count(*) from budgets where user_id = ?", Integer.class, user)).isZero();
    }

    @Test
    void aCategoryUsedByATransactionCannotBeDeleted() {
        Long user = insertUser();
        Long custom = insertCustomCategory(user, "Gym", "EXPENSE");
        insertTx(user, null, custom, "10.00", "DEBIT", "MANUAL", null);
        assertThatThrownBy(() -> jdbc.update("delete from categories where id = ?", custom))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void aCategoryUsedByABudgetCannotBeDeleted() {
        Long user = insertUser();
        Long custom = insertCustomCategory(user, "Gym", "EXPENSE");
        insertBudget(user, custom, 2026, 1, "500.00");
        assertThatThrownBy(() -> jdbc.update("delete from categories where id = ?", custom))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void anUnusedCustomCategoryCanBeDeleted() {
        Long user = insertUser();
        Long custom = insertCustomCategory(user, "Gym", "EXPENSE");
        assertThat(jdbc.update("delete from categories where id = ?", custom)).isEqualTo(1);
    }

    @Test
    void duplicateCategoryNameForOneUserIsRejected() {
        Long user = insertUser();
        insertCustomCategory(user, "Gym", "EXPENSE");
        assertThatThrownBy(() -> insertCustomCategory(user, "Gym", "EXPENSE"))
                .isInstanceOf(DataAccessException.class);
    }

    // ---------- budgets ----------

    @Test
    void budgetMonthThirteenIsRejected() {
        Long user = insertUser();
        Long food = systemCategory("Food");
        assertThatThrownBy(() -> insertBudget(user, food, 2026, 13, "500.00"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void budgetAmountOfZeroIsRejected() {
        Long user = insertUser();
        Long food = systemCategory("Food");
        assertThatThrownBy(() -> insertBudget(user, food, 2026, 1, "0.00"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void secondBudgetForTheSameCategoryAndMonthIsRejected() {
        Long user = insertUser();
        Long food = systemCategory("Food");
        insertBudget(user, food, 2026, 1, "500.00");
        assertThatThrownBy(() -> insertBudget(user, food, 2026, 1, "600.00"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void sameCategoryInAnotherMonthIsAllowed() {
        Long user = insertUser();
        Long food = systemCategory("Food");
        insertBudget(user, food, 2026, 1, "500.00");
        insertBudget(user, food, 2026, 2, "500.00");
    }
}