plugins {
    alias(libs.plugins.voidappKmpLibrary)
    alias(libs.plugins.voidappTestBalloon)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.designsystem)
            api(libs.koin.core)
            api(libs.kotlinx.coroutines.core)

            implementation(projects.core.datastore)
        }
        commonTest.dependencies {
            implementation(projects.core.testing)
        }
    }
}
