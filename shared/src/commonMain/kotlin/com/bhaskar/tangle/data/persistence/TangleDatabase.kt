package com.bhaskar.tangle.data.persistence

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.TypeConverters

@Database(
    entities = [
        ItemEntity::class,
        SpaceEntity::class,
        EmbeddingEntity::class,
        ChatMessageEntity::class
    ],
    version = 2
)
@TypeConverters(FloatArrayConverter::class)
@ConstructedBy(TangleDatabaseConstructor::class)
abstract class TangleDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun spaceDao(): SpaceDao
    abstract fun embeddingDao(): EmbeddingDao
    abstract fun chatDao(): ChatDao
}

@Suppress("NO_ACTUAL_FOR_EXPECT", "KotlinNoActualForExpect")
expect object TangleDatabaseConstructor : RoomDatabaseConstructor<TangleDatabase> {
    override fun initialize(): TangleDatabase
}
