dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
    }
}

rootProject.name = "dukkaebi-server-v2"

include(
    "common:common-core",
    "common:common-web",
    "common:common-security",
    "common:common-grpc",
    "common:common-rabbitmq",
    "common:dukkaebi-contracts",
    "gateway",
    "auth-service",
)
