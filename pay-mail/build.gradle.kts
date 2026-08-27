// Shared email abstraction: PayEmailSender + SMTP/logging impls + template
// rendering. Consumed by pay-auth and pay-autoconfigure, so it must NOT put a
// Spring Boot dependency on their compile classpath — everything Boot/mail/
// templating related is compileOnly and supplied by the host app at runtime.
//
// Filled in by the `add-billing-notifications` change.

dependencies {
    api("org.slf4j:slf4j-api")
}
