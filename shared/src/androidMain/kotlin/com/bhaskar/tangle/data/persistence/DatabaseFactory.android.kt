package com.bhaskar.tangle.data.persistence

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.bhaskar.tangle.TangleApplication
import kotlinx.coroutines.Dispatchers

actual fun createTangleDatabase(): TangleDatabase {
    val appContext = TangleApplication.appContext ?: error("Application context not initialized")
    val dbFile = appContext.getDatabasePath("tangle.db")
    return Room.databaseBuilder<TangleDatabase>(appContext, dbFile.absolutePath)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
}
