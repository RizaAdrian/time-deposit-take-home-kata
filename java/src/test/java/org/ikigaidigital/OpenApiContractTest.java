package org.ikigaidigital;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The contract is written by hand, so these tests say what it must promise. */
class OpenApiContractTest {

    private static Map<String, Object> contract;

    @BeforeAll
    static void readContract() throws IOException {
        try (InputStream yaml = Files.newInputStream(Path.of("src/main/resources/static/openapi.yaml"))) {
            contract = new Yaml().load(yaml);
        }
    }

    @Test
    void thereAreExactlyTwoOperations() {
        List<String> operations = new ArrayList<>();
        map("paths").forEach((path, item) ->
                asMap(item).keySet().forEach(method -> operations.add(method + " " + path)));

        assertThat(operations)
                .containsExactlyInAnyOrder("get /time-deposits", "post /time-deposits/balance-updates");
    }

    @Test
    void aTimeDepositHasExactlyTheReadmeFields() {
        assertObject("TimeDeposit", Map.of(
                "id", "integer/int32",
                "planType", "string",
                "balance", "number",
                "days", "integer/int32",
                "withdrawals", "array of #/components/schemas/Withdrawal"));
    }

    @Test
    void aWithdrawalHasItsIdAmountAndDate() {
        assertObject("Withdrawal", Map.of("id", "integer/int32", "amount", "number", "date", "string/date"));
    }

    @Test
    void listingTakesTwoOptionalQueryParameters() {
        List<Map<String, Object>> parameters = ((List<?>) map("paths", "/time-deposits", "get").get("parameters"))
                .stream().map(parameter -> {
                    Map<String, Object> promised = new LinkedHashMap<>(asMap(parameter));
                    promised.remove("description");
                    return promised;
                }).toList();

        // exact, so that neither can move to a header, become required or gain a maximum unnoticed
        assertThat(parameters).containsExactly(
                Map.of("name", "afterId", "in", "query",
                        "schema", Map.of("type", "integer", "format", "int32", "default", 0)),
                Map.of("name", "limit", "in", "query",
                        "schema", Map.of("type", "integer", "format", "int32", "default", 100, "minimum", 1)));
    }

    @Test
    void listingAnswersWithAnArrayAndLinksToTheNextPage() {
        assertThat(map("paths", "/time-deposits", "get", "responses")).containsOnlyKeys("200");
        assertThat(map("paths", "/time-deposits", "get", "responses", "200", "headers")).containsOnlyKeys("Link");
        assertThat(map("paths", "/time-deposits", "get", "responses", "200", "headers", "Link", "schema"))
                .isEqualTo(Map.of("type", "string"));
        assertThat(map("paths", "/time-deposits", "get", "responses", "200", "content", "application/json", "schema"))
                .isEqualTo(Map.of("type", "array", "items", Map.of("$ref", "#/components/schemas/TimeDeposit")));
    }

    @Test
    void updatingTakesNothingAndAnswersWithHowManyWereUpdated() {
        Map<String, Object> post = map("paths", "/time-deposits/balance-updates", "post");

        assertThat(post).doesNotContainKeys("requestBody", "parameters");
        assertThat(map("paths", "/time-deposits/balance-updates", "post", "responses")).containsOnlyKeys("200");
        assertThat(map("paths", "/time-deposits/balance-updates", "post",
                "responses", "200", "content", "application/json", "schema"))
                .isEqualTo(Map.of("$ref", "#/components/schemas/BalanceUpdateResult"));
        assertObject("BalanceUpdateResult", Map.of("updatedCount", "integer/int32"));
    }

    /** An object schema with exactly these fields, all required, each of the given type. */
    private void assertObject(String schema, Map<String, String> fields) {
        assertThat(map("components", "schemas", schema)).containsEntry("type", "object");
        assertThat((List<?>) map("components", "schemas", schema).get("required"))
                .map(Object::toString).containsExactlyInAnyOrderElementsOf(fields.keySet());

        Map<String, String> declared = new LinkedHashMap<>();
        map("components", "schemas", schema, "properties").forEach((name, property) ->
                declared.put(name, typeOf(asMap(property))));
        assertThat(declared).containsExactlyInAnyOrderEntriesOf(fields);
    }

    private static String typeOf(Map<String, Object> property) {
        String type = String.valueOf(property.get("type"));
        if (property.containsKey("format")) {
            type += "/" + property.get("format");
        }
        if (property.containsKey("items")) {
            type += " of " + asMap(property.get("items")).get("$ref");
        }
        return type;
    }

    private static Map<String, Object> map(String... keys) {
        Map<String, Object> current = contract;
        for (String key : keys) {
            assertThat(current).containsKey(key);
            current = asMap(current.get(key));
        }
        return current;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return (Map<String, Object>) value;
    }
}
