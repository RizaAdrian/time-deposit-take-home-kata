package org.ikigaidigital;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** NFR-4: the application serves exactly the endpoints of the contract. */
@SpringBootTest
@ActiveProfiles("test")
class EndpointsMatchContractTest {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;

    @Autowired
    private ApplicationContext context;

    @Test
    void theApplicationsOwnEndpointsAreExactlyTheContractsOperations() throws IOException {
        List<String> served = new ArrayList<>();
        mappings.getHandlerMethods().forEach((mapping, handler) -> {
            // framework routes (/error, Swagger UI) are not the application's endpoints
            if (!handler.getBeanType().getPackageName().startsWith("org.ikigaidigital")) {
                return;
            }
            assertThat(mapping.getMethodsCondition().getMethods()).as("methods of %s", mapping).isNotEmpty();
            mapping.getMethodsCondition().getMethods().forEach(method -> mapping.getPatternValues()
                    .forEach(path -> served.add(method.name().toLowerCase(Locale.ROOT) + " " + path)));
        });

        assertThat(served).containsExactlyInAnyOrderElementsOf(contractOperations());
    }

    // routes can also be declared as RouterFunction beans, which the mappings above don't list
    @Test
    void noEndpointIsDeclaredAsAFunctionalRoute() {
        assertThat(context.getBeansOfType(RouterFunction.class)).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static List<String> contractOperations() throws IOException {
        try (InputStream yaml = Files.newInputStream(Path.of("src/main/resources/static/openapi.yaml"))) {
            Map<String, Map<String, Object>> paths =
                    (Map<String, Map<String, Object>>) new Yaml().<Map<String, Object>>load(yaml).get("paths");
            return paths.entrySet().stream()
                    .flatMap(path -> path.getValue().keySet().stream().map(method -> method + " " + path.getKey()))
                    .toList();
        }
    }
}
