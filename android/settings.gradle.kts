pluginManagement {
    repositories {
        if (providers.gradleProperty("useMavenMirror").orNull == "true") {
            maven { url = uri("https://maven.aliyun.com/repository/google"); content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
            maven { url = uri("https://maven.aliyun.com/repository/public") }
        }
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
        maven { url = uri("https://repo.maven.apache.org/maven2") }
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (providers.gradleProperty("useMavenMirror").orNull == "true") {
            maven { url = uri("https://maven.aliyun.com/repository/google"); content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
            maven { url = uri("https://maven.aliyun.com/repository/public") }
        }
        google { content { includeGroupByRegex("com\\.android.*"); includeGroupByRegex("com\\.google.*"); includeGroupByRegex("androidx.*") } }
        maven { url = uri("https://repo.maven.apache.org/maven2") }
    }
}
rootProject.name = "LocalVideoFeed"
include(":app")
