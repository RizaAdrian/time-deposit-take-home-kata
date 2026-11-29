package org.ikigaidigital.e2e;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/** The whole application over HTTP, on the database it runs on in production. Skipped without Docker. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
@Import(EndToEndTest.Postgres.class)
abstract class EndToEndTest {

    // a bean, so the container lives as long as the cached application context that is connected to it
    @TestConfiguration(proxyBeanMethods = false)
    static class Postgres {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:17.12-alpine");
        }
    }

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @LocalServerPort
    private int port;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @BeforeEach
    void emptyTheTables() {
        jdbcTemplate.execute("TRUNCATE \"withdrawals\", \"timeDeposits\" RESTART IDENTITY");
    }

    protected void insertDeposit(int id, String planType, int days, String balance) {
        jdbcTemplate.update("INSERT INTO \"timeDeposits\" (\"id\", \"planType\", \"days\", \"balance\") "
                + "VALUES (?, ?, ?, CAST(? AS NUMERIC(19, 2)))", id, planType, days, balance);
    }

    protected void insertWithdrawal(int id, int timeDepositId, String amount, String date) {
        jdbcTemplate.update("INSERT INTO \"withdrawals\" (\"id\", \"timeDepositId\", \"amount\", \"date\") "
                + "VALUES (?, ?, CAST(? AS NUMERIC(19, 2)), CAST(? AS DATE))", id, timeDepositId, amount, date);
    }

    protected HttpResponse<String> get(String path) {
        return send(HttpRequest.newBuilder(uri(path)).GET());
    }

    protected HttpResponse<String> post(String path) {
        return send(HttpRequest.newBuilder(uri(path)).POST(HttpRequest.BodyPublishers.noBody()));
    }

    /** Objects become maps, arrays lists. */
    protected static Object json(HttpResponse<String> response) {
        return JSON.readValue(response.body(), Object.class);
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) {
        try {
            return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
