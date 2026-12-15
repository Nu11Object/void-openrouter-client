plugins {
    alias(libs.plugins.voidappKmpLibrary)
    alias(libs.plugins.voidappTestBalloon)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.model)
            api(libs.koin.core)
            api(libs.kotlinx.coroutines.core)

            implementation(projects.core.datastore)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(projects.core.testing)
            implementation(projects.core.network)
        }
    }
}
