package com.smartfinance;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.smartfinance.support.TestDatabaseGuard;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestDatabaseGuard.class)
class SmartFinanceApplicationTests {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void contextLoadsOnTheTestSchema() throws Exception {
        try (var connection = dataSource.getConnection()) {
            assertThat(connection.getCatalog()).isEqualTo("smart_finance_test");
        }
    }

    @Test
    void flywayAppliedV1AndV2() {
        Integer applied = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = 1", Integer.class);
        assertThat(applied).isGreaterThanOrEqualTo(2);
    }

    @Test
    void sixteenSystemCategoriesAreSeeded() {
        Integer count = jdbc.queryForObject(
                "select count(*) from categories where user_id is null", Integer.class);
        assertThat(count).isEqualTo(16);
    }
}