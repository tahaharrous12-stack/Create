package com.create.data.providers.repo

import com.create.core.ai.RemoteModel
import com.create.core.common.result.AppResult
import com.create.data.providers.FakeModelDao
import com.create.data.providers.FakeProviderDao
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import com.create.core.common.result.getOrNull

class ModelCatalogRepositoryImplTest {

    private lateinit var providerDao: FakeProviderDao
    private lateinit var modelDao: FakeModelDao
    private lateinit var repository: ModelCatalogRepositoryImpl

    @Before
    fun setUp() = runTest {
        providerDao = FakeProviderDao()
        modelDao = FakeModelDao()
        repository = ModelCatalogRepositoryImpl(modelDao, providerDao)
        // Proveedor NVIDIA (preset) para que aplique el ranking.
        providerDao.upsert(
            com.create.data.db.entity.ProviderEntity(
                id = "nvidia",
                type = com.create.core.model.ProviderType.OPENAI_COMPATIBLE,
                name = "NVIDIA",
                baseUrl = "https://integrate.api.nvidia.com/v1",
                preset = "NVIDIA",
                createdAt = 1,
                updatedAt = 1,
            ),
        )
    }

    @Test
    fun `solo se aceptan los ids que existen en remoto, sin error por los que faltan`() = runTest {
        // Remoto: solo 2 de los 5 del preset existen + 1 desconocido.
        val remote = listOf(
            RemoteModel(id = "z-ai/glm-5.3"),
            RemoteModel(id = "minimaxai/minimax-m2.7"),
            RemoteModel(id = "desconocido/nuevo-modelo"),
        )
        val count = repository.applyRemoteModels("nvidia", remote).getOrNull() ?: 0
        assertEquals(3, count)

        val models = modelDao.byProvider("nvidia")
        assertEquals(3, models.size)
        // Los del preset conservan su rank; el desconocido cae al rango base.
        assertEquals(0, models.first { it.modelId == "z-ai/glm-5.3" }.rank)
        assertEquals(3, models.first { it.modelId == "minimaxai/minimax-m2.7" }.rank)
        assertTrue(models.first { it.modelId == "desconocido/nuevo-modelo" }.rank >= 1000)
    }

    @Test
    fun `rank editado por el usuario sobrevive al refresco`() = runTest {
        repository.applyRemoteModels(
            "nvidia",
            listOf(RemoteModel(id = "z-ai/glm-5.3"), RemoteModel(id = "z-ai/glm-4.7")),
        )
        repository.setRank("nvidia", "z-ai/glm-4.7", 0)

        repository.applyRemoteModels(
            "nvidia",
            listOf(RemoteModel(id = "z-ai/glm-5.3"), RemoteModel(id = "z-ai/glm-4.7")),
        )
        val models = modelDao.byProvider("nvidia")
        assertEquals(0, models.first { it.modelId == "z-ai/glm-4.7" }.rank)
        assertTrue(models.first { it.modelId == "z-ai/glm-4.7" }.rankEdited)
    }

    @Test
    fun `modelos que desaparecen del remoto se retiran del catalogo`() = runTest {
        repository.applyRemoteModels("nvidia", listOf(RemoteModel(id = "z-ai/glm-5.3"), RemoteModel(id = "z-ai/glm-4.7")))
        repository.applyRemoteModels("nvidia", listOf(RemoteModel(id = "z-ai/glm-5.3")))
        assertEquals(listOf("z-ai/glm-5.3"), modelDao.byProvider("nvidia").map { it.modelId })
    }

    @Test
    fun `proveedor inexistente devuelve error BAD`() = runTest {
        val result = repository.applyRemoteModels("fantasma", listOf(RemoteModel(id = "x")))
        assertTrue(result is AppResult.Failure)
    }
}
