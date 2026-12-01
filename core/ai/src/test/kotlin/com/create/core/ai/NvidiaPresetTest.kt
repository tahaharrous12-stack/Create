package com.create.core.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NvidiaPresetTest {

    @Test
    fun `el ranking inicial tiene el orden especificado`() {
        assertEquals(
            listOf(
                "z-ai/glm-5.3",
                "z-ai/glm-4.7",
                "qwen/qwen3-coder-480b-a35b-instruct",
                "minimaxai/minimax-m2.7",
                "mistralai/devstral-2-123b-instruct-2512",
            ),
            NvidiaPreset.RANKED_MODEL_IDS,
        )
    }

    @Test
    fun `preset rank por id`() {
        assertEquals(0, NvidiaPreset.presetRankOf("z-ai/glm-5.3"))
        assertEquals(4, NvidiaPreset.presetRankOf("mistralai/devstral-2-123b-instruct-2512"))
        assertNull(NvidiaPreset.presetRankOf("desconocido/modelo"))
    }

    @Test
    fun `formato de clave nvapi`() {
        assertTrue(NvidiaPreset.isValidKeyFormat("nvapi-AbC123xyz"))
        assertFalse(NvidiaPreset.isValidKeyFormat("sk-AbC123xyz"))
        assertFalse(NvidiaPreset.isValidKeyFormat("nvapi-"))
        assertFalse(NvidiaPreset.isValidKeyFormat(""))
    }

    @Test
    fun `base url del preset`() {
        assertEquals("https://integrate.api.nvidia.com/v1", NvidiaPreset.BASE_URL)
    }
}
