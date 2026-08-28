plugins {
    // java-library, jacoco and io.spring.dependency-management come from the
    // root `subprojects {}` block. maven-publish is intentionally NOT applied —
    // the sample is never published.
    id("org.springframework.boot")
}

dependencies {
    implementation(project(":pay-starter"))
    implementation(project(":pay-auth-autoconfigure"))
    implementation(project(":pay-auth"))
    implementation(project(":pay-admin-autoconfigure"))

    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-thymeleaf")
    implementation("org.thymeleaf.extras:thymeleaf-extras-springsecurity6")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-client")

    runtimeOnly("org.postgresql:postgresql")
    runtimeOnly("org.flywaydb:flyway-core")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation(platform("io.zonky.test.postgres:embedded-postgres-binaries-bom:16.2.0"))
    testImplementation("io.zonky.test:embedded-postgres:2.0.7")
}
