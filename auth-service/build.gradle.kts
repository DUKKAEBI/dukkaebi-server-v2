plugins {
    java
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
    alias(libs.plugins.spotless)
}

version = "0.0.1-SNAPSHOT"

dependencyManagement {
    imports {
        mavenBom(libs.spring.cloud.bom.get().toString())
        mavenBom(libs.spring.grpc.bom.get().toString())
    }
}

dependencies {
    implementation("org.springframework.grpc:spring-grpc-server-spring-boot-starter")

    implementation(project(":common:common-core"))
    implementation(project(":common:common-web"))
    implementation(project(":common:common-security"))
    implementation(project(":common:common-grpc"))
    implementation(project(":common:common-rabbitmq"))
    implementation(project(":common:dukkaebi-contracts"))

    // --- common to every business service ---
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")
    runtimeOnly("org.postgresql:postgresql")

    // --- optional features (new-service.sh --with <feature> removes the leading "// ") ---
    // implementation("org.springframework.boot:spring-boot-starter-restclient") // @restclient

    // --- test ---
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation(libs.archunit.junit5)
    testRuntimeOnly("com.h2database:h2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
    inputs.property("withPostgresTests", providers.environmentVariable("AUTH_TEST_DB_URL").isPresent)
    inputs.property("withRedisTests", providers.environmentVariable("AUTH_TEST_REDIS_PORT").isPresent)
    systemProperty("user.timezone", "UTC")
}

tasks.bootJar {
    archiveFileName.set("app.jar")
}
