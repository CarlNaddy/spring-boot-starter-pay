// pay-auth: standalone, session-based auth flows (register / verify / reset /
// lockout / change-password / OAuth2 + OIDC linking). NO Spring Boot
// autoconfigure dependency — that is pay-auth-autoconfigure's job. Mail support
// and Thymeleaf are compileOnly; the host app supplies them via pay-mail +
// its Boot starters.

dependencies {
    api(project(":pay-mail"))

    api("org.springframework.security:spring-security-core")
    api("org.springframework.security:spring-security-web")
    api("org.springframework.security:spring-security-oauth2-client")
    api("org.springframework.security:spring-security-oauth2-jose")
    api("org.springframework.data:spring-data-jpa")
    api("org.springframework:spring-webmvc")
    api("org.springframework:spring-tx")
    api("jakarta.persistence:jakarta.persistence-api")
    api("jakarta.validation:jakarta.validation-api")

    implementation("org.slf4j:slf4j-api")
    implementation("com.fasterxml.jackson.core:jackson-databind")

    compileOnly("org.hibernate.orm:hibernate-core")

    testImplementation("org.hibernate.orm:hibernate-core")
    testImplementation("org.mockito:mockito-core")
    testImplementation("org.mockito:mockito-junit-jupiter")
    testImplementation("org.springframework:spring-test")
    testImplementation("org.hamcrest:hamcrest")
    testImplementation("com.jayway.jsonpath:json-path")
    testImplementation("org.springframework.boot:spring-boot-starter-validation")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.springframework.boot:spring-boot-test")
    testImplementation("jakarta.servlet:jakarta.servlet-api")
}
