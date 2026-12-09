package com.smartfinance.repository.spec;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.smartfinance.dto.request.TransactionFilter;
import com.smartfinance.entity.Transaction;
import com.smartfinance.entity.enums.TransactionSource;
import com.smartfinance.entity.enums.TransactionType;
import com.smartfinance.repository.TransactionRepository;
import com.smartfinance.support.TestDatabaseGuard;

/**
 * The most important security test: one user must never see another user's rows,
 * whatever the other filters say. Runs against the real test database.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestDatabaseGuard.class)
@Transactional
class TransactionIsolationTest {

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private JdbcTemplate jdbc;

    // ---------- helpers ----------

    private Long insertUser() {
        String email = "iso-" + UUID.randomUUID() + "@example.com";
        jdbc.update("insert into users (name, email, password_hash, role, currency, created_at, updated_at) "
                + "values ('Iso', ?, 'x', 'USER', 'INR', now(6), now(6))", email);
        return jdbc.queryForObject("select id from users where email = ?", Long.class, email);
    }

    private Long category(String name) {
        return jdbc.queryForObject(
                "select id from categories where user_id is null and name = ?", Long.class, name);
    }

    private void insertTx(Long userId, Long categoryId, String date, String description,
                          String amount, String type, String source, String reference) {
        jdbc.update("insert into transactions (user_id, category_id, transaction_date, description, amount, "
                + "type, source, reference_no, row_sequence, created_at, updated_at) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, 1, now(6), now(6))",
                userId, categoryId, date, description, new BigDecimal(amount), type, source, reference);
    }

    private static TransactionFilter noFilter() {
        return new TransactionFilter(null, null, null, null, null, null, null, null);
    }

    private List<Transaction> find(Long userId, TransactionFilter filter) {
        return transactionRepository.findAll(
                TransactionSpecifications.forUser(userId, filter),
                PageRequest.of(0, 100, Sort.by("id"))).getContent();
    }

    private List<Long> ownerIds(List<Transaction> rows) {
        return rows.stream().map(t -> t.getUser().getId()).distinct().toList();
    }

    // ---------- the key tests ----------

    @Test
    void userBNeverSeesUserARows() {
        Long a = insertUser();
        Long b = insertUser();
        Long food = category("Food");
        insertTx(a, food, "2026-01-10", "A secret one", "100.00", "DEBIT", "MANUAL", null);
        insertTx(a, food, "2026-01-11", "A secret two", "200.00", "DEBIT", "MANUAL", null);
        insertTx(b, food, "2026-01-12", "B only", "300.00", "DEBIT", "MANUAL", null);

        List<Transaction> forB = find(b, noFilter());

        assertThat(forB).hasSize(1);
        assertThat(forB.get(0).getDescription()).isEqualTo("B only");
        assertThat(ownerIds(forB)).containsExactly(b);
    }

    @Test
    void userARowsAreStillVisibleToUserA() {
        Long a = insertUser();
        Long b = insertUser();
        Long food = category("Food");
        insertTx(a, food, "2026-01-10", "A one", "100.00", "DEBIT", "MANUAL", null);
        insertTx(b, food, "2026-01-12", "B one", "300.00", "DEBIT", "MANUAL", null);

        assertThat(find(a, noFilter())).hasSize(1);
        assertThat(ownerIds(find(a, noFilter()))).containsExactly(a);
    }

    @Test
    void aUserWithNoRowsGetsAnEmptyList() {
        Long a = insertUser();
        Long b = insertUser();
        insertTx(a, category("Food"), "2026-01-10", "A one", "100.00", "DEBIT", "MANUAL", null);

        assertThat(find(b, noFilter())).isEmpty();
    }

    @Test
    void everyFilterStillStaysInsideTheUsersOwnRows() {
        Long a = insertUser();
        Long b = insertUser();
        Long food = category("Food");
        // Both users have a row that matches every filter below. Only B's may come back for B.
        insertTx(a, food, "2026-01-15", "swiggy order", "500.00", "DEBIT", "MANUAL", "REF1");
        insertTx(b, food, "2026-01-15", "swiggy order", "500.00", "DEBIT", "MANUAL", "REF1");

        TransactionFilter wide = new TransactionFilter(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), food, TransactionType.DEBIT,
                new BigDecimal("1.00"), new BigDecimal("1000.00"), "swiggy", TransactionSource.MANUAL);

        List<Transaction> forB = find(b, wide);
        assertThat(forB).hasSize(1);
        assertThat(ownerIds(forB)).containsExactly(b);
    }

    // ---------- each filter works on real rows ----------

    @Test
    void dateRangeIsInclusive() {
        Long u = insertUser();
        Long food = category("Food");
        insertTx(u, food, "2026-01-31", "end", "10.00", "DEBIT", "MANUAL", null);
        insertTx(u, food, "2026-02-01", "next", "10.00", "DEBIT", "MANUAL", null);
        insertTx(u, food, "2025-12-31", "before", "10.00", "DEBIT", "MANUAL", null);

        List<Transaction> rows = find(u, new TransactionFilter(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), null, null, null, null, null, null));

        assertThat(rows).extracting(Transaction::getDescription).containsExactly("end");
    }

    @Test
    void categoryFilter() {
        Long u = insertUser();
        insertTx(u, category("Food"), "2026-01-10", "meal", "10.00", "DEBIT", "MANUAL", null);
        insertTx(u, category("Rent"), "2026-01-10", "rent", "10.00", "DEBIT", "MANUAL", null);

        List<Transaction> rows = find(u, new TransactionFilter(
                null, null, category("Rent"), null, null, null, null, null));

        assertThat(rows).extracting(Transaction::getDescription).containsExactly("rent");
    }

    @Test
    void typeFilter() {
        Long u = insertUser();
        insertTx(u, category("Salary"), "2026-01-10", "pay", "1000.00", "CREDIT", "MANUAL", null);
        insertTx(u, category("Food"), "2026-01-10", "meal", "10.00", "DEBIT", "MANUAL", null);

        List<Transaction> rows = find(u, new TransactionFilter(
                null, null, null, TransactionType.CREDIT, null, null, null, null));

        assertThat(rows).extracting(Transaction::getDescription).containsExactly("pay");
    }

    @Test
    void sourceFilter() {
        Long u = insertUser();
        Long food = category("Food");
        insertTx(u, food, "2026-01-10", "typed", "10.00", "DEBIT", "MANUAL", null);
        jdbc.update("insert into bank_statements (user_id, file_name, file_hash, total_rows, imported_count, "
                + "duplicate_count, invalid_count, period_start, period_end, status, uploaded_at) "
                + "values (?, 'a.csv', ?, 1, 1, 0, 0, '2026-01-01', '2026-01-31', 'COMPLETED', now(6))",
                u, "h-" + UUID.randomUUID());
        Long statement = jdbc.queryForObject(
                "select max(id) from bank_statements where user_id = ?", Long.class, u);
        jdbc.update("insert into transactions (user_id, bank_statement_id, category_id, transaction_date, "
                + "description, amount, type, source, row_sequence, dedup_hash, created_at, updated_at) "
                + "values (?, ?, ?, '2026-01-11', 'imported', 5.00, 'DEBIT', 'BANK_STATEMENT', 1, ?, now(6), now(6))",
                u, statement, food, "d-" + UUID.randomUUID());

        List<Transaction> rows = find(u, new TransactionFilter(
                null, null, null, null, null, null, null, TransactionSource.BANK_STATEMENT));

        assertThat(rows).extracting(Transaction::getDescription).containsExactly("imported");
    }

    @Test
    void amountRangeIsInclusive() {
        Long u = insertUser();
        Long food = category("Food");
        insertTx(u, food, "2026-01-10", "low", "99.99", "DEBIT", "MANUAL", null);
        insertTx(u, food, "2026-01-10", "min", "100.00", "DEBIT", "MANUAL", null);
        insertTx(u, food, "2026-01-10", "max", "200.00", "DEBIT", "MANUAL", null);
        insertTx(u, food, "2026-01-10", "high", "200.01", "DEBIT", "MANUAL", null);

        List<Transaction> rows = find(u, new TransactionFilter(
                null, null, null, null, new BigDecimal("100.00"), new BigDecimal("200.00"), null, null));

        assertThat(rows).extracting(Transaction::getDescription).containsExactly("min", "max");
    }

    @Test
    void keywordMatchesDescriptionOrReferenceIgnoringCase() {
        Long u = insertUser();
        Long food = category("Food");
        insertTx(u, food, "2026-01-10", "SWIGGY ORDER", "10.00", "DEBIT", "MANUAL", null);
        insertTx(u, food, "2026-01-10", "other", "10.00", "DEBIT", "MANUAL", "swiggy-ref-9");
        insertTx(u, food, "2026-01-10", "nothing", "10.00", "DEBIT", "MANUAL", "xyz");

        List<Transaction> rows = find(u, new TransactionFilter(
                null, null, null, null, null, null, "Swiggy", null));

        assertThat(rows).extracting(Transaction::getDescription).containsExactly("SWIGGY ORDER", "other");
    }

    @Test
    void percentSignInTheKeywordIsLiteralNotAWildcard() {
        Long u = insertUser();
        Long food = category("Food");
        insertTx(u, food, "2026-01-10", "50% off sale", "10.00", "DEBIT", "MANUAL", null);
        insertTx(u, food, "2026-01-10", "500 items", "10.00", "DEBIT", "MANUAL", null);

        List<Transaction> rows = find(u, new TransactionFilter(
                null, null, null, null, null, null, "50%", null));

        assertThat(rows).extracting(Transaction::getDescription).containsExactly("50% off sale");
    }
}