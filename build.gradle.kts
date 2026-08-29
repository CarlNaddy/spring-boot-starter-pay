import io.spring.gradle.dependencymanagement.dsl.DependencyManagementExtension

plugins {
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.spring.dependency.management) apply false
    alias(libs.plugins.owasp.dependencycheck)
    alias(libs.plugins.spotless)
}

allprojects {
    group = "dev.payspring"
    // `-PreleaseVersion=0.1.0` (set by the publish workflow from the `v*` tag)
    // overrides the default snapshot version for a release build.
    version = (findProperty("releaseVersion") as String?)?.takeIf { it.isNotBlank() }
        ?: "0.1.0-SNAPSHOT"

    repositories {
        mavenCentral()
    }
}

/** Modules that publish a Maven artifact (everything except the sample app). */
val publishedModules = setOf(
    "pay-core", "pay-mail", "pay-stripe", "pay-autoconfigure", "pay-starter",
    "pay-auth", "pay-auth-autoconfigure", "pay-admin", "pay-admin-autoconfigure",
)

/** Modules with an enforced 80% line-coverage floor (SPEC §1.1). */
val coverageGatedModules = setOf("pay-core", "pay-stripe", "pay-auth")

val lombokVersion = "1.18.34"

subprojects {
    apply(plugin = "java-library")
    apply(plugin = "io.spring.dependency-management")
    apply(plugin = "jacoco")
    apply(plugin = "com.diffplug.spotless")

    // Apache-2.0 source header. `./gradlew spotlessApply` stamps missing headers,
    // `./gradlew spotlessCheck` reports. Report-only for 0.1.x — `enforceCheck`
    // is off so `check`/`build` do not fail on a missing header yet; a later
    // milestone flips it on once every module carries one.
    configure<com.diffplug.gradle.spotless.SpotlessExtension> {
        isEnforceCheck = false
        java {
            target("src/**/*.java")
            licenseHeaderFile(rootProject.file("gradle/license-header.txt"))
        }
    }

    the<DependencyManagementExtension>().apply {
        imports {
            mavenBom("org.springframework.boot:spring-boot-dependencies:4.1.1")
        }
    }

    extensions.configure<JavaPluginExtension> {
        // A pinned toolchain builds against 21 regardless of the JDK on PATH;
        // foojay-resolver (settings.gradle.kts) provisions one if none is installed.
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(21))
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-parameters", "-Xlint:deprecation", "-Xlint:unchecked"))
    }

    tasks.withType<Javadoc>().configureEach {
        // Javadoc completeness is enforced per module by its feature change, not
        // here — scaffold code has gaps. Keep the -javadoc jar buildable.
        (options as org.gradle.external.javadoc.StandardJavadocDocletOptions).apply {
            addStringOption("Xdoclint:none", "-quiet")
            encoding = "UTF-8"
        }
        isFailOnError = false
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }

    tasks.named<JacocoReport>("jacocoTestReport") {
        dependsOn(tasks.named("test"))
        reports {
            xml.required.set(true)
            html.required.set(true)
        }
    }
    tasks.named("test") { finalizedBy(tasks.named("jacocoTestReport")) }

    dependencies {
        "compileOnly"("org.projectlombok:lombok:$lombokVersion")
        "annotationProcessor"("org.projectlombok:lombok:$lombokVersion")
        "testImplementation"("org.junit.jupiter:junit-jupiter")
        "testImplementation"("org.assertj:assertj-core")
    }
}

// --- Publishing: main + sources + javadoc jars with full POM metadata ---
configure(subprojects.filter { it.name in publishedModules }) {
    apply(plugin = "maven-publish")

    extensions.configure<JavaPluginExtension> {
        withSourcesJar()
        withJavadocJar()
    }

    extensions.configure<PublishingExtension> {
        repositories {
            // GitHub Packages for the 0.1.x line. Credentials come from the
            // Actions runner (GITHUB_ACTOR / GITHUB_TOKEN) or, for a local
            // `./gradlew publish`, from `gpr.user` / `gpr.key` in
            // ~/.gradle/gradle.properties. See PUBLISHING.md.
            maven {
                name = "GitHubPackages"
                url = uri("https://maven.pkg.github.com/CarlNaddy/spring-boot-starter-pay")
                credentials {
                    username = System.getenv("GITHUB_ACTOR") ?: (findProperty("gpr.user") as String?)
                    password = System.getenv("GITHUB_TOKEN") ?: (findProperty("gpr.key") as String?)
                }
            }
        }
        publications {
            create<MavenPublication>("maven") {
                from(components["java"])
                // Resolve every BOM-managed dependency to a concrete version in
                // the published POM / module metadata (Maven Central requires it).
                versionMapping {
                    usage("java-api") { fromResolutionOf("runtimeClasspath") }
                    usage("java-runtime") { fromResolutionResult() }
                }
                pom {
                    name.set(project.name)
                    description.set("spring-boot-starter-pay :: ${project.name}")
                    url.set("https://github.com/CarlNaddy/spring-boot-starter-pay")
                    licenses {
                        license {
                            name.set("The Apache License, Version 2.0")
                            url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                        }
                    }
                    developers {
                        developer {
                            id.set("carlnaddy")
                            name.set("Carl Naddy")
                            email.set("nadobnykh@gmail.com")
                        }
                    }
                    scm {
                        connection.set("scm:git:https://github.com/CarlNaddy/spring-boot-starter-pay.git")
                        developerConnection.set("scm:git:ssh://git@github.com/CarlNaddy/spring-boot-starter-pay.git")
                        url.set("https://github.com/CarlNaddy/spring-boot-starter-pay")
                    }
                }
            }
        }
    }
}

// --- Coverage gate: 80% line coverage on the three core modules ---
// Armed now; SKIPPED for a module until it has test sources, so `./gradlew build`
// stays green while feature changes add their tests.
configure(subprojects.filter { it.name in coverageGatedModules }) {
    tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
        dependsOn(tasks.named("test"))
        // Skip (rather than fail) until the module actually has test sources, so
        // `./gradlew build` stays green while each feature change adds its tests.
        onlyIf { !project.the<SourceSetContainer>().getByName("test").allSource.isEmpty }
        violationRules {
            rule {
                limit {
                    counter = "LINE"
                    minimum = "0.80".toBigDecimal()
                }
            }
        }
    }
    tasks.named("check") { dependsOn(tasks.named("jacocoTestCoverageVerification")) }
}

// --- OWASP Dependency-Check: report-only for 0.1.x (not wired into `check`) ---
dependencyCheck {
    failBuildOnCVSS = 11.0f
    formats = listOf("HTML", "JSON")
}

/** Aggregated coverage across the gated modules: `./gradlew coverageReport`. */
tasks.register<JacocoReport>("coverageReport") {
    group = "verification"
    description = "Aggregated JaCoCo report for the coverage-gated modules."
    val gated = subprojects.filter { it.name in coverageGatedModules }
    gated.forEach { dependsOn(it.tasks.named("test")) }
    sourceDirectories.setFrom(gated.map { it.the<SourceSetContainer>()["main"].allSource.srcDirs })
    classDirectories.setFrom(gated.map { it.the<SourceSetContainer>()["main"].output })
    executionData.setFrom(gated.map { it.layout.buildDirectory.file("jacoco/test.exec") })
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}
