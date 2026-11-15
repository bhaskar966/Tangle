package com.bhaskar.tangle.data.persistence

import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.SpaceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Instant

class RoomSpaceRepository(
    private val spaceDao: SpaceDao,
    private val chatDao: ChatDao? = null
) : SpaceRepository {
    override suspend fun save(space: Space) = withContext(Dispatchers.IO) {
        spaceDao.insert(space.toEntity())
    }

    override suspend fun update(space: Space) = withContext(Dispatchers.IO) {
        spaceDao.insert(space.toEntity())
    }

    override fun observeAll(): Flow<List<Space>> {
        return spaceDao.observeAll()
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.IO)
    }

    override suspend fun getAll(): List<Space> = withContext(Dispatchers.IO) {
        observeAll().first()
    }

    override suspend fun getById(id: SpaceId): Space? = withContext(Dispatchers.IO) {
        spaceDao.getById(id.value)?.toDomain()
    }

    override suspend fun delete(id: SpaceId) = withContext(Dispatchers.IO) {
        chatDao?.deleteMessagesForSpace(id.value)
        spaceDao.deleteById(id.value)
    }

    private fun Space.toEntity(): SpaceEntity {
        return SpaceEntity(
            id = id.value,
            name = name,
            createdAt = createdAt.toEpochMilliseconds(),
            itemCount = itemCount,
            isUserCreated = isUserCreated
        )
    }

    private fun SpaceEntity.toDomain(): Space {
        return Space(
            id = SpaceId(id),
            name = name,
            createdAt = Instant.fromEpochMilliseconds(createdAt),
            itemCount = itemCount,
            isUserCreated = isUserCreated
        )
    }
}
