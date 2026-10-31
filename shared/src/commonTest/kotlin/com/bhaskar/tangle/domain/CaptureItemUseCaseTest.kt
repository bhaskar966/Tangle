package com.bhaskar.tangle.domain

import com.bhaskar.tangle.domain.fakes.FakeItemRepository
import com.bhaskar.tangle.domain.model.ContentType
import com.bhaskar.tangle.domain.model.ExtractionStatus
import com.bhaskar.tangle.domain.usecase.CaptureItemUseCase
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CaptureItemUseCaseTest {

    @Test
    fun `test item is captured and saved with PENDING status`() = runBlocking {
        val repo = FakeItemRepository()
        val useCase = CaptureItemUseCase(repo)

        val item = useCase.execute(ContentType.IMAGE, "/test/path")
        
        assertEquals(ExtractionStatus.PENDING, item.extractionStatus)
        assertTrue(item.id.value.isNotBlank())
        
        val saved = repo.getById(item.id)
        assertEquals(item, saved)
    }
}
