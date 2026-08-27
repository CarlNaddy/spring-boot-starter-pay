// This module has no code of its own. It exists purely as a dependency
// aggregator, same purpose as any Spring Boot "spring-boot-starter-*" POM:
// `implementation("dev.payspring:pay-starter:...")` is all a consuming
// app needs to get payments working end to end.

dependencies {
    api(project(":pay-autoconfigure"))
    api(project(":pay-stripe"))

    runtimeOnly("org.postgresql:postgresql")
    runtimeOnly("org.flywaydb:flyway-core")
}
