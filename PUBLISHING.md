# Publishing

`spring-boot-starter-pay` publishes the `0.1.x` line to **GitHub Packages**.
Maven Central is the documented target for `1.0.0` (see the end of this file).

## Modules published

Every library module — the sample app is not published:

`pay-core`, `pay-mail`, `pay-stripe`, `pay-autoconfigure`, `pay-starter`,
`pay-auth`, `pay-auth-autoconfigure`, `pay-admin`, `pay-admin-autoconfigure`.

Each is published with its `-sources` and `-javadoc` jars and a POM carrying
license, developer, and SCM metadata.

## Cutting a release (`0.1.x`)

1. Make sure `main` is green (the `build` workflow passed for the SHA).
2. Tag and push:
   ```bash
   git tag v0.1.0
   git push origin v0.1.0
   ```
3. The `publish` workflow (`.github/workflows/publish.yml`) runs:
   - a gate `build` job for that SHA — publish does not run if it fails;
   - `./gradlew publish -PreleaseVersion=0.1.0`, which pushes every module to
     GitHub Packages at `dev.payspring:<module>:0.1.0`;
   - `softprops/action-gh-release`, creating a GitHub Release with generated
     notes.

The version is derived from the tag: `v0.1.0` → `0.1.0`. Without
`-PreleaseVersion`, the build stays at `0.1.0-SNAPSHOT`.

## Consuming `0.1.x`

GitHub Packages requires authentication even for public packages. Use a personal
access token with the `read:packages` scope.

`~/.gradle/gradle.properties`:
```properties
gpr.user=YOUR_GITHUB_USERNAME
gpr.key=YOUR_GITHUB_TOKEN_WITH_read:packages
```

`build.gradle.kts`:
```kotlin
repositories {
    mavenCentral()
    maven {
        url = uri("https://maven.pkg.github.com/CarlNaddy/spring-boot-starter-pay")
        credentials {
            username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_ACTOR")
            password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN")
        }
    }
}

dependencies {
    implementation("dev.payspring:pay-starter:0.1.0")
    implementation("dev.payspring:pay-auth-autoconfigure:0.1.0")
    // optional:
    implementation("dev.payspring:pay-admin-autoconfigure:0.1.0")
}
```

Maven `~/.m2/settings.xml`:
```xml
<servers>
  <server>
    <id>github-payspring</id>
    <username>YOUR_GITHUB_USERNAME</username>
    <password>YOUR_GITHUB_TOKEN_WITH_read:packages</password>
  </server>
</servers>
```
```xml
<repositories>
  <repository>
    <id>github-payspring</id>
    <url>https://maven.pkg.github.com/CarlNaddy/spring-boot-starter-pay</url>
  </repository>
</repositories>
```

## Publishing from a workstation

```bash
GITHUB_ACTOR=you GITHUB_TOKEN=ghp_xxx ./gradlew publish -PreleaseVersion=0.1.0
```
(or set `gpr.user` / `gpr.key` in `~/.gradle/gradle.properties`). `publish`
targets the `GitHubPackages` repository defined in the root `build.gradle.kts`.
`./gradlew publishToMavenLocal` stays available for local testing.

## Maven Central — the `1.0.0` path (not yet active)

Planned for the `1.0.0` milestone, kept here as the checklist:

1. **Sonatype namespace.** Register `dev.payspring` on Central Portal
   (`central.sonatype.com`) and verify domain ownership.
2. **GPG signing.** Generate a key, publish it to `keys.openpgp.org`, and add
   `signing.keyId` / `signing.password` / `signing.secretKeyRingFile` (or the
   in-memory `signingKey` variant) as CI secrets. Apply the `signing` plugin to
   the published modules and `sign(publishing.publications["maven"])`.
3. **Publishing plugin.** Add `com.vanniktech.maven.publish` (or the
   `central-publishing-maven-plugin` equivalent) pointed at the Central Portal
   endpoint.
4. **POM completeness.** Already satisfied — name, description, URL, license,
   developer, SCM are set in the root `build.gradle.kts`.
5. **Staging validation.** Publish to a staging repository, run the Central
   validation, then release.
6. **Flip the docs.** Replace the GitHub Packages consumer snippet above with the
   plain `mavenCentral()` instructions.
