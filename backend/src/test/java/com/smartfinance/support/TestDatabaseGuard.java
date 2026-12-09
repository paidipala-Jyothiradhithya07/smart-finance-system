package com.smartfinance.support;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;

@TestComponent
public class TestDatabaseGuard {

    @Autowired
    public TestDatabaseGuard(DataSource dataSource) throws Exception {
        try (var connection = dataSource.getConnection()) {
            String catalog = connection.getCatalog();
            if (!"smart_finance_test".equals(catalog)) {
                throw new IllegalStateException(
                        "Tests must run on smart_finance_test but are connected to: " + catalog);
            }
        }
    }
}