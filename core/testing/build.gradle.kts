plugins {
    alias(libs.plugins.voidappKmpLibrary)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            api(projects.core.model)
            api(projects.core.security)

            api(libs.kotlinx.coroutines.test)
            api(libs.testBalloon.core)
            api(libs.ktor.client.core)
            api(libs.ktor.client.mock)
            api(libs.kotlinx.serialization.json)
            api(libs.androidx.datastore.preferences)

            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }
    }
}
