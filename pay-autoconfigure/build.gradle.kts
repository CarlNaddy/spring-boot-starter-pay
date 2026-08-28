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
    compileOnly("org.springframework:spring-context-support")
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
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.junit)
    testImplementation("org.postgresql:postgresql")
    testImplementation(libs.wiremock)
}
