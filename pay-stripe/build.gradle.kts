// pay-stripe: the Stripe adapter. The ONLY module where `com.stripe.*` may be
// referenced. Implements the pay-core PaymentProcessor SPI against stripe-java
// 33.x through an injected StripeClient — no `com.stripe.Stripe.*` static state.
// Tests run fully offline against WireMock fixtures; a live smoke test runs only
// when STRIPE_TEST_API_KEY is set.

dependencies {
    api(project(":pay-core"))
    api(libs.stripe.java)
    implementation("org.slf4j:slf4j-api")
    // pay-core's JPA entities carry Hibernate mapping annotations
    // (@UuidGenerator(style = TIME), @JdbcTypeCode); StripeSyncMapper reads those
    // classes, so Hibernate must be compile-visible to resolve the annotation
    // types — otherwise javac emits "unknown enum constant Style.TIME". Not
    // transitive / not published (compileOnly), same arrangement as pay-core:
    // the host app provides Hibernate at runtime.
    compileOnly("org.hibernate.orm:hibernate-core")
    // Stripe's models expose raw payloads as com.google.gson.JsonObject; the
    // webhook mapper reads object ids straight from that. gson is already on the
    // runtime classpath transitively via stripe-java — this makes it compile-visible.
    implementation("com.google.code.gson:gson")

    testImplementation("org.springframework:spring-context")
    testImplementation("org.springframework.data:spring-data-jpa")
    testImplementation("org.hibernate.orm:hibernate-core")
    testImplementation("org.mockito:mockito-core")
    testImplementation("org.mockito:mockito-junit-jupiter")
    testImplementation(libs.wiremock)
}
