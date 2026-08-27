// pay-core: interfaces, JPA entities, domain events, the webhook idempotency
// guard. NO Spring Boot dependency — only spring-context, spring-data-jpa,
// jakarta.persistence/validation, slf4j. Hibernate is compileOnly (for the
// @JdbcTypeCode / @UuidGenerator annotations); the host app provides it at
// runtime.

dependencies {
    api("org.springframework:spring-context")
    api("org.springframework.data:spring-data-jpa")
    api("jakarta.persistence:jakarta.persistence-api")
    api("jakarta.validation:jakarta.validation-api")
    implementation("org.slf4j:slf4j-api")

    compileOnly("org.hibernate.orm:hibernate-core")

    testImplementation("org.hibernate.orm:hibernate-core")
    testImplementation("org.mockito:mockito-core")
    testImplementation("org.mockito:mockito-junit-jupiter")
}
