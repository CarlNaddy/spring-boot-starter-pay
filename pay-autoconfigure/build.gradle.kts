// pay-autoconfigure: @AutoConfiguration wiring, PayProperties, the webhook
// endpoint, metrics and health. Depends on pay-core; pay-stripe and the
// actuator/micrometer types are compile-only so an app that does not want them
// pays nothing.

dependencies {
    api(project(":pay-core"))
    api(project(":pay-mail"))
    compileOnly(project(":pay-stripe"))

    api("org.springframework.boot:spring-boot-autoconfigure")
    api("org.springframework.boot:spring-boot-starter-data-jpa")
    api("org.springframework.boot:spring-boot-starter-web")

    compileOnly("org.springframework.boot:spring-boot-starter-actuator")
    compileOnly("io.micrometer:micrometer-core")
    compileOnly("org.flywaydb:flyway-core")

    annotationProcessor("org.springframework.boot:spring-boot-autoconfigure-processor")
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")

    testImplementation(project(":pay-stripe"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-actuator")
    testImplementation("io.micrometer:micrometer-core")
    testImplementation("org.flywaydb:flyway-core")
    testImplementation("org.flywaydb:flyway-database-postgresql")
    testImplementation("org.postgresql:postgresql")
    // Real PostgreSQL for the integration test, no Docker required: an in-process
    // server from a downloaded binary (cached under ~/.embedded-pg).
    testImplementation(platform("io.zonky.test.postgres:embedded-postgres-binaries-bom:18.6.0"))
    testImplementation("io.zonky.test:embedded-postgres:2.0.7")
    testImplementation(libs.wiremock)
}
