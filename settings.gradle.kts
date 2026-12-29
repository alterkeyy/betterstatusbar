import java.util.Properties

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    val local = Properties()
    file("local.properties").takeIf { it.isFile }?.inputStream()?.use { local.load(it) }
    val packageUser = providers.environmentVariable("GITHUB_ACTOR").orNull ?: local.getProperty("gpr.user")
    val packageToken = providers.environmentVariable("GITHUB_PACKAGES_TOKEN").orNull ?: local.getProperty("gpr.key")
    repositories {
        mapOf(
            "oneui-design" to "io.github.tribalfs",
            "sesl-androidx" to "sesl.androidx",
            "sesl-material-components-android" to "sesl.com.google.android.material"
        ).forEach { (repo, group) ->
            exclusiveContent {
                forRepository {
                    maven("https://maven.pkg.github.com/tribalfs/$repo") {
                        credentials {
                            username = packageUser
                            password = packageToken
                        }
                        authentication { create<BasicAuthentication>("basic") }
                    }
                }
                filter { includeGroupAndSubgroups(group) }
            }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "betterstatusbar"
include(":app")
