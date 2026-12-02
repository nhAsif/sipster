package org.sipster.db

import app.cash.sqldelight.db.SqlDriver

expect class DatabaseDriverFactory {
    fun createDriver(): SqlDriver
}

fun createSipsterDatabase(driverFactory: DatabaseDriverFactory): SipsterDatabase =
    SipsterDatabase(driverFactory.createDriver())
