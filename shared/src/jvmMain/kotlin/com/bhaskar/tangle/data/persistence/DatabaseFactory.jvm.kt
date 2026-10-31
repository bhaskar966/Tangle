package com.bhaskar.tangle.data.persistence

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.Dispatchers
import java.io.File

actual fun createTangleDatabase(): TangleDatabase {
    val dbFile = File(System.getProperty("user.home"), ".tangle/tangle.db")
    dbFile.parentFile.mkdirs()
    return Room.databaseBuilder<TangleDatabase>(dbFile.absolutePath)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
}
