pluginManagement {
    includeBuild("../../..")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

includeBuild("../../..") {
    dependencySubstitution {
        substitute(module("io.github.samzhu.topplecat:topplecat-junit"))
            .using(project(":topplecat-junit"))
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "topplecat-spec-review-reading"
