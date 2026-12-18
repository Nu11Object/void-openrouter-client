package com.nullo.voidapp.core.desktop

import de.infix.testBalloon.framework.core.testSuite
import io.kotest.matchers.shouldBe
import java.nio.file.Path
import java.nio.file.Paths

private const val APP_ID = "com.nullo.voidapp"
private val home = Paths.get("/home/user")

private fun absolutePath(name: String): String = Paths.get(name).toAbsolutePath().toString()

private fun resolve(osName: String, environment: Map<String, String?> = emptyMap()): Path =
    DesktopAppDirs.resolveDataDir(
        osName = osName,
        environment = environment::get,
        home = home,
        appId = APP_ID
    )

val DesktopAppDirsTest by testSuite {

    testSuite("Windows") {
        listOf("Windows 11", "Windows 10").forEach { osName ->
            test("uses an absolute LOCALAPPDATA on $osName") {
                val expected = Paths.get(absolutePath("custom/localappdata")).resolve(APP_ID)

                resolve(osName, mapOf("LOCALAPPDATA" to absolutePath("custom/localappdata"))) shouldBe expected
            }
        }

        listOf(
            "missing" to null,
            "empty" to "",
            "blank" to "   ",
            "relative" to "relative/localappdata"
        ).forEach { (description, localAppData) ->
            test("falls back to AppData/Local when LOCALAPPDATA is $description") {
                val expected = home.resolve("AppData").resolve("Local").resolve(APP_ID)

                resolve("Windows 11", mapOf("LOCALAPPDATA" to localAppData)) shouldBe expected
            }
        }
    }

    testSuite("macOS") {
        test("uses Application Support and ignores environment variables") {
            val expected = home.resolve("Library").resolve("Application Support").resolve(APP_ID)
            val environment = mapOf(
                "XDG_DATA_HOME" to absolutePath("custom/xdg"),
                "LOCALAPPDATA" to absolutePath("custom/localappdata")
            )

            resolve("Mac OS X", environment) shouldBe expected
        }
    }

    testSuite("Linux and other operating systems") {
        listOf("Linux", "FreeBSD").forEach { osName ->
            test("uses an absolute XDG_DATA_HOME on $osName") {
                val expected = Paths.get(absolutePath("custom/xdg")).resolve(APP_ID)

                resolve(osName, mapOf("XDG_DATA_HOME" to absolutePath("custom/xdg"))) shouldBe expected
            }

            listOf(
                "missing" to null,
                "empty" to "",
                "blank" to "   ",
                "relative" to "relative/xdg"
            ).forEach { (description, xdgDataHome) ->
                test("falls back to .local/share on $osName when XDG_DATA_HOME is $description") {
                    val expected = home.resolve(".local").resolve("share").resolve(APP_ID)

                    resolve(osName, mapOf("XDG_DATA_HOME" to xdgDataHome)) shouldBe expected
                }
            }
        }
    }

    testSuite("appId") {
        test("is the last path segment in every branch") {
            val results = listOf(
                resolve("Windows 11", mapOf("LOCALAPPDATA" to absolutePath("custom/localappdata"))),
                resolve("Windows 11"),
                resolve("Mac OS X"),
                resolve("Linux", mapOf("XDG_DATA_HOME" to absolutePath("custom/xdg"))),
                resolve("Linux")
            )

            results.forEach { it.fileName.toString() shouldBe APP_ID }
        }
    }
}
