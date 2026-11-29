rootProject.name = "vertrags-waechter"

include("fachschicht", "persistenz", "benachrichtigung", "http")

dependencyResolutionManagement {
    repositories { mavenCentral() }
}
