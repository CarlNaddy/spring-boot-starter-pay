// Server-rendered Thymeleaf admin UI (browse + refund/subscription/webhook-retry
// actions + audit log). Opt-in; not part of pay-starter. No dependency on
// pay-auth — admin access is a configurable Spring Security authority.

dependencies {
    api(project(":pay-core"))

    api("org.springframework:spring-webmvc")
    api("org.thymeleaf:thymeleaf-spring6")
    api("org.springframework.security:spring-security-web")
    implementation("org.springframework.security:spring-security-config")

    compileOnly("jakarta.servlet:jakarta.servlet-api")
    // For the @Entity annotations only; the host app brings Hibernate at runtime
    // (same arrangement as pay-core).
    compileOnly("org.hibernate.orm:hibernate-core")

    testImplementation(project(":pay-stripe"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-web")
    testImplementation("org.springframework.boot:spring-boot-starter-thymeleaf")
    testImplementation("org.springframework.boot:spring-boot-starter-security")
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.flywaydb:flyway-core")
    testImplementation("org.flywaydb:flyway-database-postgresql")
    testImplementation("org.postgresql:postgresql")
    testImplementation(platform("io.zonky.test.postgres:embedded-postgres-binaries-bom:18.6.0"))
    testImplementation("io.zonky.test:embedded-postgres:2.0.7")
}
