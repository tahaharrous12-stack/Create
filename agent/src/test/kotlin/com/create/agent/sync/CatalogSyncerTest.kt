package com.create.agent.sync

import com.create.agent.FakeCatalogRepository
import com.create.agent.FakeProviderRepository
import com.create.agent.FakeResolver
import com.create.agent.key
import com.create.agent.provider
import com.create.core.model.KeyStatus
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSyncerTest {

    @Test
    fun `refresca con la primera clave sana y aplica el listado remoto`() = runTest {
        val fakeProviders = FakeProviderRepository(
            providerList = listOf(provider("nvidia")),
            keys = mapOf(
                "nvidia" to listOf(
                    key("k1", "nvidia", KeyStatus.AUTH_FAILED),
                    key("k2", "nvidia"),
                ),
            ),
            secrets = mapOf("k2" to "nvapi-secreto"),
        )
        val catalog = FakeCatalogRepository(emptyMap())
        val syncer = CatalogSyncer(FakeResolver(emptyMap()), fakeProviders, catalog)

        val result = syncer.refresh("nvidia")

        assertTrue(result is AppResult.Success)
        assertEquals(2, (result as AppResult.Success).data)
    }

    @Test
    fun `sin claves sanas devuelve error sin consultar la red`() = runTest {
        val fakeProviders = FakeProviderRepository(
            providerList = listOf(provider("nvidia")),
            keys = mapOf("nvidia" to listOf(key("k1", "nvidia", KeyStatus.AUTH_FAILED))),
            secrets = emptyMap(),
        )
        val syncer = CatalogSyncer(FakeResolver(emptyMap()), fakeProviders, FakeCatalogRepository(emptyMap()))

        val result = syncer.refresh("nvidia")

        assertTrue(result is AppResult.Failure)
        assertEquals("BAD", (result as AppResult.Failure).error.category)
    }

    @Test
    fun `proveedor inexistente devuelve error MODEL`() = runTest {
        val syncer = CatalogSyncer(
            FakeResolver(emptyMap()),
            FakeProviderRepository(providerList = emptyList()),
            FakeCatalogRepository(emptyMap()),
        )
        val result = syncer.refresh("fantasma")
        assertTrue(result is AppResult.Failure)
        assertEquals("MODEL", (result as AppResult.Failure).error.category)
    }

    @Test
    fun `fallo del listado remoto se propaga`() = runTest {
        val failingResolver = object : com.create.core.ai.ModelListResolver {
            override fun listPort(provider: com.create.core.model.Provider) = object : com.create.core.ai.ModelListPort {
                override suspend fun listModels(apiKey: String): AppResult<List<com.create.core.ai.RemoteModel>> =
                    AppResult.Failure(CreateError.Network())
            }
        }
        val syncer = CatalogSyncer(
            failingResolver,
            FakeProviderRepository(
                providerList = listOf(provider("nvidia")),
                keys = mapOf("nvidia" to listOf(key("k1", "nvidia"))),
                secrets = mapOf("k1" to "s"),
            ),
            FakeCatalogRepository(emptyMap()),
        )
        val result = syncer.refresh("nvidia")
        assertTrue(result is AppResult.Failure)
        assertEquals("NETWORK", (result as AppResult.Failure).error.category)
    }
}
