dependencies {
    api(project(":pay-core"))
    api(libs.stripe.java)
    implementation("org.slf4j:slf4j-api")
}
