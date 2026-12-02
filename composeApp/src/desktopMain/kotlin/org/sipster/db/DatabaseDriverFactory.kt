package org.sipster.db

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import java.io.File

actual class DatabaseDriverFactory(
    private val dbPath: String = defaultDesktopDbPath(),
) {
    actual fun createDriver(): SqlDriver {
        val dbFile = File(dbPath)
        dbFile.parentFile?.mkdirs()
        val driver = JdbcSqliteDriver(url = "jdbc:sqlite:${dbFile.absolutePath}")
        val currentVersion = driver.executeQuery(
            identifier = null,
            sql = "PRAGMA user_version;",
            mapper = { cursor ->
                QueryResult.Value(if (cursor.next().value) cursor.getLong(0) ?: 0L else 0L)
            },
            parameters = 0,
        ).value

        val targetVersion = SipsterDatabase.Schema.version
        if (currentVersion == 0L) {
            SipsterDatabase.Schema.create(driver)
            driver.execute(null, "PRAGMA user_version = $targetVersion;", 0)
        } else if (currentVersion < targetVersion) {
            SipsterDatabase.Schema.migrate(driver, currentVersion, targetVersion)
            driver.execute(null, "PRAGMA user_version = $targetVersion;", 0)
        }
        return driver
    }

    companion object {
        fun defaultDesktopDbPath(): String {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            val baseDir = when {
                os.contains("win") -> {
                    val appData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                        ?: System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                    if (appData != null) File(appData, "SIPster")
                    else File(System.getProperty("user.home"), ".sipster")
                }
                os.contains("mac") -> File(
                    System.getProperty("user.home"),
                    "Library/Application Support/SIPster",
                )
                else -> {
                    val xdgData = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                    if (xdgData != null) File(xdgData, "sipster")
                    else File(System.getProperty("user.home"), ".local/share/sipster")
                }
            }
            return File(baseDir, "sipster.db").absolutePath
        }
    }
}
