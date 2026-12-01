package com.create.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.create.core.model.Capability
import com.create.core.model.Modality
import com.create.core.model.ProviderType
import com.create.data.db.entity.ApiKeyEntity
import com.create.data.db.entity.ModelEntity
import com.create.data.db.entity.ProviderEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ProviderSchemaTest {

    private lateinit var database: CreateDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, CreateDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `proveedor claves y modelos hacen ida y vuelta`() = runTest {
        database.providerDao().upsert(
            ProviderEntity(id = "nvidia", type = ProviderType.OPENAI_COMPATIBLE, name = "NVIDIA", createdAt = 1, updatedAt = 1),
        )
        val key = ApiKeyEntity(
            id = "k1",
            providerId = "nvidia",
            label = "principal",
            fingerprint = "fp1",
            ciphertextB64 = "AAAA",
            ivB64 = "BBBB",
            createdAt = 2,
        )
        assertTrue(database.apiKeyDao().insert(key) > 0)
        database.modelDao().upsertAll(
            listOf(
                ModelEntity(
                    providerId = "nvidia",
                    modelId = "z-ai/glm-5.3",
                    displayName = "GLM 5.3",
                    modality = Modality.TEXT,
                    capabilities = setOf(Capability.STREAMING, Capability.TOOL_CALLING),
                    rank = 0,
                ),
            ),
        )
        assertEquals(1, database.apiKeyDao().countByProvider("nvidia"))
        assertEquals(1, database.modelDao().countByProvider("nvidia"))
        val model = database.modelDao().find("nvidia", "z-ai/glm-5.3")
        assertEquals(setOf(Capability.STREAMING, Capability.TOOL_CALLING), model?.capabilities)
    }

    @Test
    fun `mismo fingerprint en el mismo proveedor se rechaza, en otro se permite`() = runTest {
        database.providerDao().upsert(
            ProviderEntity(id = "nvidia", type = ProviderType.OPENAI_COMPATIBLE, name = "NVIDIA", createdAt = 1, updatedAt = 1),
        )
        database.providerDao().upsert(
            ProviderEntity(id = "openai", type = ProviderType.OPENAI_COMPATIBLE, name = "OpenAI", createdAt = 1, updatedAt = 1),
        )
        val key = { providerId: String ->
            ApiKeyEntity(
                id = "k-$providerId",
                providerId = providerId,
                label = "l",
                fingerprint = "fp-dup",
                ciphertextB64 = "AAAA",
                ivB64 = "BBBB",
                createdAt = 2,
            )
        }
        assertTrue(database.apiKeyDao().insert(key("nvidia")) > 0)
        assertEquals(-1L, database.apiKeyDao().insert(key("nvidia")))
        assertTrue(database.apiKeyDao().insert(key("openai")) > 0)
    }

    @Test
    fun `borrar proveedor borra sus claves y modelos en cascada`() = runTest {
        database.providerDao().upsert(
            ProviderEntity(id = "nvidia", type = ProviderType.OPENAI_COMPATIBLE, name = "NVIDIA", createdAt = 1, updatedAt = 1),
        )
        database.apiKeyDao().insert(
            ApiKeyEntity(id = "k1", providerId = "nvidia", label = "l", fingerprint = "fp", ciphertextB64 = "A", ivB64 = "B", createdAt = 2),
        )
        database.modelDao().upsertAll(
            listOf(ModelEntity(providerId = "nvidia", modelId = "m", displayName = "m", rank = 0)),
        )
        database.providerDao().deleteById("nvidia")
        assertEquals(0, database.apiKeyDao().countByProvider("nvidia"))
        assertEquals(0, database.modelDao().countByProvider("nvidia"))
    }

    @Test
    fun `rank editado sobrevive a setEnabled y updateRank lo marca`() = runTest {
        database.providerDao().upsert(
            ProviderEntity(id = "nvidia", type = ProviderType.OPENAI_COMPATIBLE, name = "NVIDIA", createdAt = 1, updatedAt = 1),
        )
        database.modelDao().upsertAll(
            listOf(ModelEntity(providerId = "nvidia", modelId = "m", displayName = "m", rank = 5, rankEdited = false)),
        )
        database.modelDao().updateRank("nvidia", "m", 1)
        database.modelDao().setEnabled("nvidia", "m", false)
        val model = database.modelDao().find("nvidia", "m")
        assertEquals(1, model?.rank)
        assertEquals(true, model?.rankEdited)
        assertEquals(false, model?.enabled)
    }
}
