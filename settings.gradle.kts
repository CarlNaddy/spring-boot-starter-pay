plugins {
    // Lets the Java toolchain be auto-provisioned when no JDK 21 is installed,
    // so the build works with only the wrapper + any JDK on PATH.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "spring-boot-starter-pay"

include(
    "pay-core",
    "pay-mail",
    "pay-stripe",
    "pay-autoconfigure",
    "pay-starter",
    "pay-auth",
    "pay-auth-autoconfigure",
    "pay-admin",
    "pay-admin-autoconfigure",
    "samples:demo-app",
)
