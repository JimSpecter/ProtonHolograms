pluginManagement {
    repositories {
        providers.gradleProperty("fairyRepo").orNull?.let { location ->
            exclusiveContent {
                forRepository { maven { url = java.io.File(location).toURI() } }
                filter { includeGroup("io.fairyproject") }
            }
        }
        gradlePluginPortal()
        mavenCentral()
        maven("https://repo.imanity.dev/imanity-libraries")
    }
}

rootProject.name = "ProtonHolograms"
