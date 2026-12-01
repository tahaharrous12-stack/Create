package com.create.core.chat

import com.create.core.chat.AgentConnectionState.CONNECTED
import com.create.core.chat.AgentConnectionState.CONNECTING
import com.create.core.chat.AgentConnectionState.DEAD
import com.create.core.chat.AgentConnectionState.RECONNECTING
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AgentLinkStateTest {

    @Test
    fun `conexion normal`() = runTest {
        val link = AgentLinkState()
        link.onConnecting()
        assertEquals(CONNECTING, link.state.first())
        link.onConnected()
        assertEquals(CONNECTED, link.state.first())
    }

    @Test
    fun `el proceso muriendo marca DEAD para ofrecer reanudar`() = runTest {
        val link = AgentLinkState()
        link.onConnecting()
        link.onConnected()
        link.onBinderDied()
        assertEquals(DEAD, link.state.first())
    }

    @Test
    fun `reanudar vuelve a conectar`() = runTest {
        val link = AgentLinkState()
        link.onConnecting()
        link.onConnected()
        link.onBinderDied()
        link.onReconnect()
        assertEquals(CONNECTING, link.state.first())
        link.onConnected()
        assertEquals(CONNECTED, link.state.first())
    }

    @Test
    fun `desconexion temporal va a RECONNECTING y muerte directa a DEAD`() {
        val link = AgentLinkState()
        link.onConnecting()
        link.onConnected()
        link.onDisconnected()
        assertEquals(RECONNECTING, link.state.value)
        link.onBinderDied()
        assertEquals(DEAD, link.state.value)
    }

    @Test
    fun `desconexion sin conexion previa no cambia el estado`() = runTest {
        val link = AgentLinkState()
        link.onDisconnected()
        assertEquals(AgentConnectionState.IDLE, link.state.first())
    }
}
