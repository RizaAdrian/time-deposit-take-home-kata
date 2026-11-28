# Tech Stack

Technology choices and constraints for the Java time deposit kata. Update this file whenever a dependency is added or a choice is made.

## In use now (from `pom.xml`)

Versions come from `spring-boot-starter-parent`, except Java, `datasource-proxy` and `springdoc`. Resolved with `mvn dependency:list`.

| Area | Technology | Version |
|------|------------|---------|
| Language | Java | `release` 17; local JDK is 21 |
| Build | Maven (surefire, failsafe, spring-boot plugin) | 3.9.16 locally |
| Backend framework | Spring Boot (webmvc, data-jpa, jdbc, flyway starters) | 4.2.0 (Spring 7.1.0) |
| Web server | Tomcat (embedded) | 11.0.27 |
| ORM | Hibernate | 7.4.15.Final |
| JDBC | Spring JDBC (`NamedParameterJdbcTemplate`); locks a chunk and batch-saves balances, see `docs/002-scalability.md` | 7.1.0 |
| JSON | Jackson 3 (`tools.jackson`), via webmvc | 3.1.8 |
| Connection pool | HikariCP, default settings; no custom thread pool | 7.1.0 |
| Migrations | Flyway, with `flyway-database-postgresql` | 12.11.0 |
| Database driver (runtime) | PostgreSQL; see `docs/001-database.md` | 42.7.14 |
| Database (tests) | H2 in PostgreSQL mode (test scope). Flyway warns that it hasn't been verified with this H2 version | 2.5.252 |
| Unit testing | JUnit Jupiter, with parameterized tests (via `spring-boot-starter-test`) | 6.1.3 |
| JPA test slice | `spring-boot-starter-data-jpa-test` (`@DataJpaTest`) | 4.2.0 |
| Batching evidence | `datasource-proxy` (test scope): proves a chunk is saved as one batch | 1.11.1 |
| API contract | A hand-written `openapi.yaml` (OpenAPI 3.0.3), no code generator | - |
| Swagger UI | `springdoc-openapi-starter-webmvc-ui` (built on Spring Boot 4.2.0) | 3.2.1 |
| End-to-end testing | Testcontainers (PostgreSQL, JUnit) with `spring-boot-testcontainers`; image `postgres:17.12-alpine`; needs Docker | 2.0.5 |
| Assertions | AssertJ | 3.27.7 |
| Mocking | Mockito arrives with the test starter; no test uses it | 5.24.0 |

## Planned (not yet added)

| Area | Technology | Reason |
|------|------------|--------|
| Architecture test | ArchUnit (test scope) | Checks type references, including within one package, which an import scan misses |
| Coverage | JaCoCo (report only, no build gate) | Coverage is a guide, per the interviewer's tips |


## Constraints

- **Architecture:** Hexagonal dependency rule, with familiar Spring layer names. The domain has no Spring imports. The service has no JPA, JDBC or web types.
- **Shared class:** `TimeDeposit` keeps its public API, and `TimeDepositCalculator.updateBalance(List<TimeDeposit>)` keeps its signature and behavior.
- **API surface:** exactly two REST endpoints. One updates all balances; the other gets the time deposits, paginated, with withdrawals.
- **Schema:** the `timeDeposits` and `withdrawals` tables use the names given in `../README.md`.
- **Money:** `TimeDeposit.balance` is a `Double` and has to stay that way. Use `BigDecimal` for amounts in new code, such as withdrawals.
- **Thread safety:** the calculator and the interest policies are stateless and immutable. No mutable object is shared between requests.
- **No over-engineering:** no custom thread pools, extra tables or batch frameworks. Bigger-scale options are documented as next steps in `docs/002-scalability.md`.
- **Java version:** don't use language features newer than Java 17.
- **Linting:** none is configured.
