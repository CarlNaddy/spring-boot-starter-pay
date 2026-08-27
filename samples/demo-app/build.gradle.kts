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

    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-thymeleaf")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-client")

    runtimeOnly("org.postgresql:postgresql")
    runtimeOnly("org.flywaydb:flyway-core")
}
