package com.lambrk.android

import com.lambrk.android.core.crypto.E2eeCrypto
import com.lambrk.android.core.crypto.Payload
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class E2eeCryptoTest {
    private val alice = E2eeCrypto.newKeyPair()
    private val bob = E2eeCrypto.newKeyPair()
    private val eve = E2eeCrypto.newKeyPair()
    private val alicePublic = E2eeCrypto.encode(alice.public.encoded)
    private val bobPublic = E2eeCrypto.encode(bob.public.encoded)
    private val members = mapOf("alice" to alicePublic, "bob" to bobPublic)

    private fun message() = E2eeCrypto.seal(Payload("hello"), "chat|alice", alice.private, alicePublic, members)

    @Test
    fun membersCanReadIncludingTheSender() {
        val sealed = message()
        assertEquals("hello", E2eeCrypto.open(sealed, "chat|alice", "bob", bob.private)?.t)
        assertEquals("hello", E2eeCrypto.open(sealed, "chat|alice", "alice", alice.private)?.t)
        assertEquals(alicePublic, E2eeCrypto.senderKey(sealed))
    }

    @Test
    fun theWordsAreNotInTheMessage() = assertEquals(false, message().contains("hello"))

    @Test
    fun othersCannotReadIt() {
        assertNull(E2eeCrypto.open(message(), "chat|alice", "bob", eve.private))
        assertNull(E2eeCrypto.open(message(), "chat|alice", "eve", eve.private))
    }

    @Test
    fun itCannotBeMovedToAnotherChatOrSender() {
        assertNull(E2eeCrypto.open(message(), "other|alice", "bob", bob.private))
        assertNull(E2eeCrypto.open(message(), "chat|bob", "bob", bob.private))
    }

    @Test
    fun backupOpensOnlyWithThePin() {
        val locked = E2eeCrypto.lock(alice.private.encoded, "246810")
        assertArrayEquals(alice.private.encoded, E2eeCrypto.unlock(locked, "246810"))
        assertNull(E2eeCrypto.unlock(locked, "000000"))
    }

    @Test
    fun bothSidesSeeTheSameSafetyCode() {
        assertEquals(E2eeCrypto.safetyCode(alicePublic, bobPublic), E2eeCrypto.safetyCode(bobPublic, alicePublic))
        assertNotEquals(
            E2eeCrypto.safetyCode(alicePublic, bobPublic),
            E2eeCrypto.safetyCode(alicePublic, E2eeCrypto.encode(eve.public.encoded))
        )
    }
}
