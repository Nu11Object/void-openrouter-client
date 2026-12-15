package com.nullo.voidapp.core.data.settings.data

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nullo.voidapp.core.designsystem.theme.AppTheme
import com.nullo.voidapp.core.testing.FakePreferencesDataStore
import de.infix.testBalloon.framework.core.testSuite
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch

private val appThemeKey = stringPreferencesKey("app_theme")

private class SettingsRepositoryEnv {
    val dataStore = FakePreferencesDataStore()
    val repository = SettingsRepositoryImpl(dataStore)
}

val SettingsRepositoryImplTest by testSuite {
    testFixture { SettingsRepositoryEnv() } asParameterForEach {

        testSuite("appTheme") {
            test("defaults to SYSTEM when nothing is stored") { env ->
                env.repository.appTheme.first() shouldBe AppTheme.SYSTEM
            }

            listOf("NOT_A_THEME", "").forEach { stored ->
                test("falls back to SYSTEM for the stored value \"$stored\"") { env ->
                    env.dataStore.edit {
                        it[appThemeKey] = stored
                    }

                    env.repository.appTheme.first() shouldBe AppTheme.SYSTEM
                }
            }

            test("emits the new value after setAppTheme") { env ->
                val emissions = mutableListOf<AppTheme>()

                coroutineScope {
                    val job = launch(start = CoroutineStart.UNDISPATCHED) {
                        env.repository.appTheme.take(2).toList(emissions)
                    }
                    env.repository.setAppTheme(AppTheme.DARK)
                    job.join()
                }

                emissions shouldBe listOf(AppTheme.SYSTEM, AppTheme.DARK)
            }
        }

        testSuite("setAppTheme") {
            AppTheme.entries.forEach { theme ->
                test("stores $theme by name and reads it back") { env ->
                    env.repository.setAppTheme(theme)

                    env.repository.appTheme.first() shouldBe theme
                    env.dataStore.data.first()[appThemeKey] shouldBe theme.name
                }
            }
        }

        testSuite("clear") {
            test("resets appTheme to SYSTEM and empties the preferences") { env ->
                env.repository.setAppTheme(AppTheme.DARK)

                env.repository.clear()

                env.repository.appTheme.first() shouldBe AppTheme.SYSTEM
                env.dataStore.data.first().asMap() shouldBe emptyMap()
            }
        }
    }
}
