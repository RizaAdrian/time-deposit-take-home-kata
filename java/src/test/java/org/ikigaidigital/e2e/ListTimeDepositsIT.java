package org.ikigaidigital.e2e;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URI;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class ListTimeDepositsIT extends EndToEndTest {

    private static final Pattern NEXT = Pattern.compile("<([^>]+)>; rel=\"next\"");

    // E2E-1
    @Test
    void eachDepositHasExactlyTheReadmeFieldsAndItsOwnWithdrawalsInIdOrder() {
        // inserted out of id order, so that PostgreSQL would show a missing ORDER BY
        insertDeposit(2, "student", 200, "200.00");
        insertDeposit(1, "basic", 45, "1234.50");
        insertWithdrawal(3, 1, "5.25", "2026-02-15");
        insertWithdrawal(1, 1, "1.00", "2026-01-31");

        HttpResponse<String> response = get("/time-deposits");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response)).isEqualTo(List.of(
                Map.of("id", 1, "planType", "basic", "balance", 1234.5, "days", 45, "withdrawals", List.of(
                        Map.of("id", 1, "amount", 1.0, "date", "2026-01-31"),
                        Map.of("id", 3, "amount", 5.25, "date", "2026-02-15"))),
                Map.of("id", 2, "planType", "student", "balance", 200.0, "days", 200, "withdrawals", List.of())));
    }

    // E2E-2
    @ParameterizedTest(name = "{0} deposits, pages of 3")
    @ValueSource(ints = {2, 3, 4, 7})
    void followingTheNextLinksReturnsEveryDepositExactlyOnceInIdOrder(int count) {
        // ids with gaps, inserted from the highest down
        List<Integer> ids = IntStream.rangeClosed(1, count).map(n -> n * 10).boxed().toList();
        for (int i = ids.size() - 1; i >= 0; i--) {
            insertDeposit(ids.get(i), "basic", 45, "100.00");
        }

        List<Object> seen = new ArrayList<>();
        String next = "/time-deposits?limit=3";
        int pages = 0;
        while (next != null) {
            HttpResponse<String> response = get(next);
            assertThat(response.statusCode()).isEqualTo(200);
            seen.addAll(idsOf(response));
            String link = nextLink(response);
            next = link == null ? null : resolve(next, link);
            assertThat(++pages).isLessThanOrEqualTo(count);
        }

        assertThat(seen).containsExactlyElementsOf(ids);
        // the last page was not full, or it was the empty page after an exact multiple
        assertThat(pages).isEqualTo(count / 3 + 1);
    }

    // E2E-2
    @Test
    void aLimitAboveTheMaximumIsReducedAndStillLinksOnward() {
        jdbcTemplate.execute("INSERT INTO \"timeDeposits\" (\"id\", \"planType\", \"days\", \"balance\") "
                + "SELECT n, 'basic', 45, 100.00 FROM generate_series(1, 1001) AS n");

        HttpResponse<String> first = get("/time-deposits?limit=5000");

        assertThat(idsOf(first)).hasSize(1000);
        // no leading slash, so a proxy's path prefix survives when the client resolves it against the request
        assertThat(nextLink(first)).isEqualTo("time-deposits?afterId=1000&limit=1000");
        assertThat(idsOf(get(resolve("/time-deposits?limit=5000", nextLink(first))))).containsExactly(1001);
    }

    // E2E-6
    @Test
    void withNoDepositsTheListIsEmptyAndHasNoNextLink() {
        HttpResponse<String> response = get("/time-deposits");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json(response)).isEqualTo(List.of());
        assertThat(nextLink(response)).isNull();
    }

    /** Resolves a link as a client would: against the URL it came from. */
    private static String resolve(String requested, String link) {
        return URI.create(requested).resolve(link).toString();
    }

    private static List<Object> idsOf(HttpResponse<String> response) {
        return ((List<?>) json(response)).stream().<Object>map(item -> ((Map<?, ?>) item).get("id")).toList();
    }

    private static String nextLink(HttpResponse<String> response) {
        return response.headers().firstValue("Link").map(link -> {
            Matcher matcher = NEXT.matcher(link);
            assertThat(matcher.matches()).as("Link header %s", link).isTrue();
            return matcher.group(1);
        }).orElse(null);
    }
}
