// Google 托管的 Maven Central 官方镜像：优先走它，命中失败 404 时 Gradle 自动回退 mavenCentral()。
// 仅改变仓库解析顺序，不改动任何依赖坐标或版本号；用于规避 repo.maven.apache.org 的 HTTP 429 限流。
pluginManagement {
    repositories {
        google()
        maven { name = "MavenCentralMirror"; url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven { name = "MavenCentralMirror"; url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        mavenCentral()
    }
}

rootProject.name = "shufang-reader"
include(":app")
include(":benchmark")
include(":third_party:subsampling-scale-image-view")

include(":third_party:backdrop")
include(":third_party:word-converters")
