package com.nullo.voidapp.core.data.session.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nullo.voidapp.core.model.ActiveModelRef
import com.nullo.voidapp.core.model.chatmodel.TuningParameter
import com.nullo.voidapp.core.model.imagemodel.ImageParameter
import com.nullo.voidapp.core.model.imagemodel.ImageParameterValue
import com.nullo.voidapp.core.network.createAppJson
import com.nullo.voidapp.core.testing.FakePreferencesDataStore
import de.infix.testBalloon.framework.core.testSuite
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

private val json = createAppJson()

private val activeModelTypeKey = stringPreferencesKey("active_model_type")
private val activeModelIdKey = stringPreferencesKey("active_model_id")
private val chatTuningParametersKey = stringPreferencesKey("chat_tuning_parameters_json")
private val imageParametersKey = stringPreferencesKey("image_parameters_json")
private val thinkingEnabledKey = booleanPreferencesKey("thinking_enabled")
private val webSearchEnabledKey = booleanPreferencesKey("web_search_enabled")

private val imageParametersSerializer = MapSerializer(
    keySerializer = String.serializer(),
    valueSerializer = ImageParameterValue.serializer()
)

private class SessionRepositoryEnv {
    val dataStore = FakePreferencesDataStore()
    val repository = SessionRepositoryImpl(dataStore = dataStore, json = json)
}

val SessionRepositoryImplTest by testSuite {
    testFixture { SessionRepositoryEnv() } asParameterForEach {

        testSuite("activeModel") {
            test("is null when nothing is stored") { env ->
                env.repository.activeModel.first() shouldBe null
            }

            test("maps the CHAT type to a chat model ref") { env ->
                env.dataStore.edit {
                    it[activeModelTypeKey] = "CHAT"
                    it[activeModelIdKey] = "test/chat"
                }

                env.repository.activeModel.first() shouldBe ActiveModelRef.Chat("test/chat")
            }

            test("maps the IMAGE type to an image model ref") { env ->
                env.dataStore.edit {
                    it[activeModelTypeKey] = "IMAGE"
                    it[activeModelIdKey] = "test/image"
                }

                env.repository.activeModel.first() shouldBe ActiveModelRef.Image("test/image")
            }

            test("is null when the id is stored without a type") { env ->
                env.dataStore.edit {
                    it[activeModelIdKey] = "test/chat"
                }

                env.repository.activeModel.first() shouldBe null
            }

            test("is null for an unknown type") { env ->
                env.dataStore.edit {
                    it[activeModelTypeKey] = "AUDIO"
                    it[activeModelIdKey] = "test/audio"
                }

                env.repository.activeModel.first() shouldBe null
            }

            test("is null when the type is stored without an id") { env ->
                env.dataStore.edit {
                    it[activeModelTypeKey] = "CHAT"
                }

                env.repository.activeModel.first() shouldBe null
            }

            test("emits the new value after setActiveModel") { env ->
                val emissions = mutableListOf<ActiveModelRef?>()

                coroutineScope {
                    val job = launch(start = CoroutineStart.UNDISPATCHED) {
                        env.repository.activeModel.take(2).toList(emissions)
                    }
                    env.repository.setActiveModel(ActiveModelRef.Chat("test/chat"))
                    job.join()
                }

                emissions shouldBe listOf(null, ActiveModelRef.Chat("test/chat"))
            }
        }

        testSuite("setActiveModel") {
            test("stores CHAT as the type together with the id") { env ->
                env.repository.setActiveModel(ActiveModelRef.Chat("test/chat"))

                val preferences = env.dataStore.data.first()
                preferences[activeModelTypeKey] shouldBe "CHAT"
                preferences[activeModelIdKey] shouldBe "test/chat"
            }

            test("stores IMAGE as the type together with the id") { env ->
                env.repository.setActiveModel(ActiveModelRef.Image("test/image"))

                val preferences = env.dataStore.data.first()
                preferences[activeModelTypeKey] shouldBe "IMAGE"
                preferences[activeModelIdKey] shouldBe "test/image"
            }

            test("removes stored parameters when switching to a different id") { env ->
                env.dataStore.edit {
                    it[activeModelIdKey] = "old/model"
                    it[chatTuningParametersKey] = "{}"
                    it[imageParametersKey] = "{}"
                }

                env.repository.setActiveModel(ActiveModelRef.Chat("new/model"))

                val preferences = env.dataStore.data.first()
                preferences[chatTuningParametersKey] shouldBe null
                preferences[imageParametersKey] shouldBe null
            }

            test("keeps stored parameters when the id stays the same") { env ->
                env.dataStore.edit {
                    it[activeModelIdKey] = "same/model"
                    it[chatTuningParametersKey] = "{}"
                    it[imageParametersKey] = "{}"
                }

                env.repository.setActiveModel(ActiveModelRef.Chat("same/model"))

                val preferences = env.dataStore.data.first()
                preferences[chatTuningParametersKey] shouldBe "{}"
                preferences[imageParametersKey] shouldBe "{}"
            }
        }

        testSuite("chatTuningParameters") {
            test("is empty when nothing is stored") { env ->
                env.repository.chatTuningParameters.first() shouldBe emptyMap()
            }

            test("keeps only known parameter keys") { env ->
                env.dataStore.edit {
                    it[chatTuningParametersKey] =
                        """{"${TuningParameter.TEMPERATURE.key}":0.5,"unknown_parameter":1.5}"""
                }

                env.repository.chatTuningParameters.first() shouldBe mapOf(
                    TuningParameter.TEMPERATURE to 0.5
                )
            }

            test("is empty for non-JSON text") { env ->
                env.dataStore.edit {
                    it[chatTuningParametersKey] = "not json"
                }

                env.repository.chatTuningParameters.first() shouldBe emptyMap()
            }

            test("is empty for a JSON array") { env ->
                env.dataStore.edit {
                    it[chatTuningParametersKey] = """[1,2,3]"""
                }

                env.repository.chatTuningParameters.first() shouldBe emptyMap()
            }
        }

        testSuite("setChatTuningParameters") {
            test("round trips several parameters") { env ->
                val parameters = mapOf(
                    TuningParameter.TEMPERATURE to 0.7,
                    TuningParameter.TOP_K to 40.0,
                    TuningParameter.SEED to 42.0
                )

                env.repository.setChatTuningParameters(parameters)

                env.dataStore.data.first()[chatTuningParametersKey].shouldNotBeNull()
                env.repository.chatTuningParameters.first() shouldBe parameters
            }

            test("replaces the whole stored map") { env ->
                env.repository.setChatTuningParameters(mapOf(TuningParameter.TEMPERATURE to 0.1))
                env.repository.setChatTuningParameters(mapOf(TuningParameter.TOP_K to 10.0))

                env.repository.chatTuningParameters.first() shouldBe mapOf(
                    TuningParameter.TOP_K to 10.0
                )
            }
        }

        testSuite("imageParameters") {
            test("is empty when nothing is stored") { env ->
                env.repository.imageParameters.first() shouldBe emptyMap()
            }

            test("keeps only known parameter keys") { env ->
                val raw = json.encodeToString(
                    imageParametersSerializer,
                    mapOf(
                        ImageParameter.SIZE.key to ImageParameterValue.Text("1024x1024"),
                        "unknown_parameter" to ImageParameterValue.Number(1.0)
                    )
                )
                env.dataStore.edit {
                    it[imageParametersKey] = raw
                }

                env.repository.imageParameters.first() shouldBe mapOf(
                    ImageParameter.SIZE to ImageParameterValue.Text("1024x1024")
                )
            }

            test("is empty for non-JSON text") { env ->
                env.dataStore.edit {
                    it[imageParametersKey] = "not json"
                }

                env.repository.imageParameters.first() shouldBe emptyMap()
            }

            test("is empty for a JSON array") { env ->
                env.dataStore.edit {
                    it[imageParametersKey] = """[1,2,3]"""
                }

                env.repository.imageParameters.first() shouldBe emptyMap()
            }
        }

        testSuite("setImageParameters") {
            test("round trips text and number values") { env ->
                val parameters = mapOf(
                    ImageParameter.SIZE to ImageParameterValue.Text("1024x1024"),
                    ImageParameter.SEED to ImageParameterValue.Number(42.0)
                )

                env.repository.setImageParameters(parameters)

                env.dataStore.data.first()[imageParametersKey].shouldNotBeNull()
                env.repository.imageParameters.first() shouldBe parameters
            }

            test("replaces the whole stored map") { env ->
                env.repository.setImageParameters(
                    mapOf(ImageParameter.SIZE to ImageParameterValue.Text("first"))
                )
                env.repository.setImageParameters(
                    mapOf(ImageParameter.SEED to ImageParameterValue.Number(7.0))
                )

                env.repository.imageParameters.first() shouldBe mapOf(
                    ImageParameter.SEED to ImageParameterValue.Number(7.0)
                )
            }
        }

        testSuite("thinkingEnabled") {
            test("defaults to false") { env ->
                env.repository.thinkingEnabled.first() shouldBe false
            }

            test("round trips true and back to false") { env ->
                env.repository.setThinkingEnabled(true)
                env.repository.thinkingEnabled.first() shouldBe true
                env.dataStore.data.first()[thinkingEnabledKey] shouldBe true

                env.repository.setThinkingEnabled(false)
                env.repository.thinkingEnabled.first() shouldBe false
                env.dataStore.data.first()[thinkingEnabledKey] shouldBe false
            }

            test("is not changed by setting web search") { env ->
                env.repository.setWebSearchEnabled(true)

                env.repository.thinkingEnabled.first() shouldBe false
            }
        }

        testSuite("webSearchEnabled") {
            test("defaults to false") { env ->
                env.repository.webSearchEnabled.first() shouldBe false
            }

            test("round trips true and back to false") { env ->
                env.repository.setWebSearchEnabled(true)
                env.repository.webSearchEnabled.first() shouldBe true
                env.dataStore.data.first()[webSearchEnabledKey] shouldBe true

                env.repository.setWebSearchEnabled(false)
                env.repository.webSearchEnabled.first() shouldBe false
                env.dataStore.data.first()[webSearchEnabledKey] shouldBe false
            }

            test("is not changed by setting thinking") { env ->
                env.repository.setThinkingEnabled(true)

                env.repository.webSearchEnabled.first() shouldBe false
            }
        }

        testSuite("clear") {
            test("resets every flow and empties the preferences") { env ->
                env.repository.setActiveModel(ActiveModelRef.Image("test/image"))
                env.repository.setChatTuningParameters(mapOf(TuningParameter.TEMPERATURE to 0.5))
                env.repository.setImageParameters(
                    mapOf(ImageParameter.SEED to ImageParameterValue.Number(1.0))
                )
                env.repository.setThinkingEnabled(true)
                env.repository.setWebSearchEnabled(true)

                env.repository.clear()

                env.repository.activeModel.first() shouldBe null
                env.repository.chatTuningParameters.first() shouldBe emptyMap()
                env.repository.imageParameters.first() shouldBe emptyMap()
                env.repository.thinkingEnabled.first() shouldBe false
                env.repository.webSearchEnabled.first() shouldBe false
                env.dataStore.data.first().asMap() shouldBe emptyMap()
            }
        }
    }
}
