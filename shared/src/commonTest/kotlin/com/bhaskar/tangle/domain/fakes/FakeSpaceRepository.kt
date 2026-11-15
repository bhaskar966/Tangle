package com.bhaskar.tangle.domain.fakes

import com.bhaskar.tangle.domain.model.Space
import com.bhaskar.tangle.domain.model.SpaceId
import com.bhaskar.tangle.domain.repository.SpaceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSpaceRepository : SpaceRepository {
    private val spaces = mutableMapOf<SpaceId, Space>()
    private val flow = MutableStateFlow<List<Space>>(emptyList())

    override suspend fun save(space: Space) {
        spaces[space.id] = space
        flow.value = spaces.values.toList()
    }

    override suspend fun update(space: Space) {
        spaces[space.id] = space
        flow.value = spaces.values.toList()
    }

    override fun observeAll(): Flow<List<Space>> = flow

    override suspend fun getAll(): List<Space> = spaces.values.toList()

    override suspend fun getById(id: SpaceId): Space? = spaces[id]

    override suspend fun delete(id: SpaceId) {
        spaces.remove(id)
        flow.value = spaces.values.toList()
    }
}
