plugins {
    alias(libs.plugins.voidappKmpLibrary)
    alias(libs.plugins.voidappKmpSerialization)
    alias(libs.plugins.voidappTestBalloon)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.utils)
            implementation(projects.core.security)

            api(libs.koin.core)
            api(libs.kotlinx.coroutines.core)

            implementation(libs.ktor.client.core)
        }
        commonTest.dependencies {
            implementation(projects.core.testing)
            implementation(projects.core.fakes)
            implementation(projects.core.network)
            implementation(libs.ktor.client.mock)
        }
    }
}
