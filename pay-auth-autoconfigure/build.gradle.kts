// pay-auth-autoconfigure: turns pay-auth into a drop-in starter — a default
// SecurityFilterChain, service/controller bean wiring, PayAuthMailService on top
// of pay-mail's sender, the optional PayUser -> PayCustomer bridge, and the auth
// Flyway migrations in-jar.

dependencies {
    api(project(":pay-auth"))
    compileOnly(project(":pay-autoconfigure")) // PayCustomer bridge only — optional

    api("org.springframework.boot:spring-boot-autoconfigure")
    api("org.springframework.boot:spring-boot-starter-security")
    api("org.springframework.boot:spring-boot-starter-oauth2-client")
    api("org.springframework.boot:spring-boot-starter-validation")
    api("org.springframework.boot:spring-boot-starter-data-jpa")
    api("org.springframework.boot:spring-boot-starter-web")

    compileOnly("org.springframework:spring-context-support")
    compileOnly("org.flywaydb:flyway-core")

    annotationProcessor("org.springframework.boot:spring-boot-autoconfigure-processor")
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")

    testImplementation(project(":pay-autoconfigure"))
    testImplementation(project(":pay-stripe"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.springframework.boot:spring-boot-starter-thymeleaf")
    testImplementation("org.flywaydb:flyway-core")
    testImplementation("org.flywaydb:flyway-database-postgresql")
    testImplementation("org.postgresql:postgresql")
    testImplementation(platform("io.zonky.test.postgres:embedded-postgres-binaries-bom:18.6.0"))
    testImplementation("io.zonky.test:embedded-postgres:2.0.7")
}
