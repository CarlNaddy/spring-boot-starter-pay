// Shared email abstraction: PayEmailSender + SMTP/logging impls + template
// rendering. Consumed by pay-auth and pay-autoconfigure, so it must NOT put a
// Spring Boot dependency on their compile classpath — everything Boot/mail/
// templating related is compileOnly and supplied by the host app at runtime.

dependencies {
    api("org.slf4j:slf4j-api")

    compileOnly("org.springframework:spring-context")
    compileOnly("org.springframework:spring-context-support")
    compileOnly("org.springframework.boot:spring-boot-autoconfigure")
    compileOnly("jakarta.mail:jakarta.mail-api")
    compileOnly("org.thymeleaf:thymeleaf")

    testImplementation("org.springframework:spring-context")
    testImplementation("org.springframework:spring-context-support")
    testImplementation("org.springframework.boot:spring-boot-autoconfigure")
    testImplementation("org.springframework.boot:spring-boot-test")
    testImplementation("org.springframework:spring-test")
    testImplementation("org.mockito:mockito-core")
    testImplementation("jakarta.mail:jakarta.mail-api")
    testImplementation("org.eclipse.angus:angus-mail")
    testImplementation("org.thymeleaf:thymeleaf")
    testImplementation("ch.qos.logback:logback-classic")
}
