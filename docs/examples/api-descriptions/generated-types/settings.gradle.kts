pluginManagement {
    includeBuild("../../../../")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

includeBuild("../../../../") {
    dependencySubstitution {
        substitute(module("io.github.samzhu.topplecat:topplecat-junit"))
            .using(project(":topplecat-junit"))
    }
}

rootProject.name = "topplecat-api-descriptions-generated-types"
