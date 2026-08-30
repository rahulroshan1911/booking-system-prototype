package com.example.booking.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Confirms - explicitly and loudly - that the test suite is actually connected
 * to a real PostgreSQL database, not some other datasource.
 *
 * Run it on its own with:
 *   mvn test -Dtest=DatabaseConnectivityTest
 *
 * and read the "Connected to database:" line it prints. If Postgres isn't
 * running or the credentials in src/test/resources/application.yml are wrong,
 * this test (and every other @SpringBootTest in the project) fails fast at
 * context startup with a connection error, rather than silently running
 * against some fallback database.
 */
@SpringBootTest
class DatabaseConnectivityTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void connectsToARealPostgresDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();

            String productName = metaData.getDatabaseProductName();
            String productVersion = metaData.getDatabaseProductVersion();
            String url = metaData.getURL();

            System.out.println("=================================================================");
            System.out.println(" Connected to database: " + productName + " " + productVersion);
            System.out.println(" JDBC URL:              " + url);
            System.out.println("=================================================================");

            assertThat(productName)
                    .as("tests must run against PostgreSQL, not H2 or any other database")
                    .isEqualToIgnoringCase("PostgreSQL");
            assertThat(url).contains("jdbc:postgresql:");
        }
    }
}
