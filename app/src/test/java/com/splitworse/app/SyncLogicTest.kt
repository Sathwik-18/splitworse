package com.splitworse.app

import com.splitworse.app.data.Aes
import com.splitworse.app.data.Clock
import com.splitworse.app.data.Invite
import com.splitworse.app.data.Op
import com.splitworse.app.data.OpBody
import com.splitworse.app.data.OpJson
import com.splitworse.app.data.OpLog
import com.splitworse.app.data.Repository
import com.splitworse.app.data.replay
import com.splitworse.app.domain.ExpenseData
import com.splitworse.app.domain.SplitSpec
import com.splitworse.app.domain.describe
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SyncLogicTest {

    private var tick = 0
    private fun op(body: OpBody, author: String = "me", g: String = "g", millis: Long = 1000L + tick) =
        Op(id = "op${tick++}", groupId = g, author = author, clock = Clock(millis, 0, author), body = body)

    @Test fun aesRoundTripAndTamperDetection() {
        val key = Aes.newKey()
        val sealed = Aes.seal(key, "hello".toByteArray(), "op:g:1:1")
        assertArrayEquals("hello".toByteArray(), Aes.open(key, sealed, "op:g:1:1"))
        // Same data claimed to be a different op/group: rejected.
        assertTrue(runCatching { Aes.open(key, sealed, "op:other:1:1") }.isFailure)
        // Wrong key: rejected.
        assertTrue(runCatching { Aes.open(Aes.newKey(), sealed, "op:g:1:1") }.isFailure)
        // Same plaintext encrypts differently each time (random nonce).
        assertFalse(sealed.contentEquals(Aes.seal(key, "hello".toByteArray(), "op:g:1:1")))
    }

    @Test fun inviteCodeRoundTripInsideAMessage() {
        val inv = Invite("group-1", "inv-1", 1, "a2V5", "Goa Trip 🌴")
        val msg = "Join \"Goa Trip\" on Splitworse.\n\nPaste this code:\n\n${inv.encode()}\n\nValid for 7 days."
        assertEquals(inv, Invite.parse(msg))
        assertNull(Invite.parse("hello"))
        assertNull(Invite.parse("SW1.notvalidbase64json"))
    }

    @Test fun claimingAPlaceholderMovesTheirHistory() {
        val equal = SplitSpec.Equal(listOf("me", "ph"))
        val ops = listOf(
            op(OpBody.CreateGroup("Goa", "TRIP")),
            op(OpBody.AddMember("me", "Asha", false)),
            op(OpBody.AddMember("ph", "Ravi", true)),
            op(OpBody.AddExpense("e1", ExpenseData("Hotel", 2_000, 0, payers = mapOf("me" to 2_000L), split = equal))),
            op(OpBody.AddPayment("p1", "ph", "me", 300, 0)),
            op(OpBody.ClaimPlaceholder("ph", "Ravi K"), author = "ravi-uid"),
            // An offline phone that hadn't seen the claim still uses the old id:
            op(OpBody.AddExpense("e2", ExpenseData("Cab", 400, 0, payers = mapOf("ph" to 400L), split = equal))),
        )
        val g = replay(ops).groups.getValue("g")
        assertFalse("ph" in g.members)
        assertEquals("Ravi K", g.members.getValue("ravi-uid").name)
        assertFalse(g.members.getValue("ravi-uid").isPlaceholder)
        // Hotel: Ravi owes 1000, paid back 300 -> owes 700; Cab: Ravi paid 400, Asha owes 200 -> Ravi owes 500.
        assertEquals(mapOf("me" to 500L, "ravi-uid" to -500L), g.nets())
        assertEquals("ravi-uid", g.payments.getValue("p1").from)
    }

    @Test fun cannotClaimTwiceOrClaimARealMember() {
        val ops = listOf(
            op(OpBody.CreateGroup("Goa", "TRIP")),
            op(OpBody.AddMember("me", "Asha", false)),
            op(OpBody.AddMember("ph", "Ravi", true)),
            op(OpBody.ClaimPlaceholder("ph", "Ravi"), author = "ravi-uid"),
            op(OpBody.ClaimPlaceholder("ph", "Imposter"), author = "other-uid"),
            op(OpBody.ClaimPlaceholder("me", "Imposter"), author = "other-uid"),
        )
        val g = replay(ops).groups.getValue("g")
        assertEquals(setOf("me", "ravi-uid"), g.members.keys)
    }

    @Test fun opLogIsEncryptedAndMigratesPhase1PlainLines() {
        val file = File.createTempFile("ops", ".jsonl").apply { deleteOnExit() }
        val plain = op(OpBody.CreateGroup("Old", "TRIP"), author = "old-local-id")
        file.writeText(OpJson.encodeToString(Op.serializer(), plain) + "\n")

        OpLog.migratePlainIds(file, "old-local-id", "uid-123")
        val key = Aes.newKey()
        val read = OpLog(file, key).readAll()
        assertEquals("uid-123", read.single().author)
        assertTrue(file.readLines().none { it.startsWith("{") || it.contains("Old") }) // now encrypted on disk
        assertEquals(read, OpLog(file, key).readAll())
        assertTrue(OpLog(file, Aes.newKey()).readAll().isEmpty()) // wrong key reads nothing
    }

    @Test fun lateArrivingOlderOpsAreReplayedInOrder() {
        val file = File.createTempFile("ops", ".jsonl").apply { deleteOnExit() }
        val repo = Repository(OpLog(file, Aes.newKey()), "me", "dev")
        val create = op(OpBody.CreateGroup("Goa", "TRIP"), millis = 10)
        val rename = op(OpBody.UpdateGroup("Goa 2025", "TRIP", true), millis = 30)
        val olderRename = op(OpBody.UpdateGroup("Goa trip", "TRIP", true), millis = 20)
        repo.receive(listOf(create, rename))
        repo.receive(listOf(olderRename, rename)) // older op arrives late, plus a duplicate
        assertEquals("Goa 2025", repo.state.value.groups.getValue("g").name) // latest clock still wins
        assertEquals(3, repo.allOps().size)
        assertTrue(repo.has(olderRename.id))
    }

    @Test fun commentsOnlyDeletableByTheirAuthorAndFollowClaims() {
        val equal = SplitSpec.Equal(listOf("me", "ph"))
        val ops = listOf(
            op(OpBody.CreateGroup("Goa", "TRIP")),
            op(OpBody.AddMember("me", "Asha", false)),
            op(OpBody.AddMember("ph", "Ravi", true)),
            op(OpBody.AddExpense("e1", ExpenseData("Hotel", 2_000, 0, payers = mapOf("me" to 2_000L), split = equal))),
            op(OpBody.AddComment("c1", "e1", "Was breakfast included?")),
            op(OpBody.AddComment("c2", "e1", "Yes!"), author = "ravi-uid"),
            op(OpBody.AddComment("c3", "missing-expense", "ignored")),
            op(OpBody.DeleteComment("c2")), // "me" tries to delete Ravi's comment: ignored
            op(OpBody.DeleteComment("c1")), // own comment: deleted
        )
        val g = replay(ops).groups.getValue("g")
        assertEquals(listOf("Yes!"), g.commentsOn("e1").map { it.text })
        assertFalse("c3" in g.comments)
    }

    @Test fun activitySentences() {
        val ops = listOf(
            op(OpBody.CreateGroup("Goa", "TRIP")),
            op(OpBody.AddMember("me", "Asha", false)),
            op(OpBody.AddMember("ravi", "Ravi", false), author = "ravi"),
            op(OpBody.AddExpense("e1", ExpenseData("Dinner", 120_000, 0, payers = mapOf("ravi" to 120_000L), split = SplitSpec.Equal(listOf("me", "ravi")))), author = "ravi"),
            op(OpBody.AddPayment("p1", "me", "ravi", 60_000, 0)),
            op(OpBody.AddComment("c1", "e1", "Thanks!"), author = "ravi"),
            op(OpBody.RemoveMember("ravi"), author = "ravi"),
        )
        val g = replay(ops).groups.getValue("g")
        val text = ops.mapNotNull { describe(it, g, "me")?.text }
        assertEquals("You created the group", text[0])
        assertEquals("Ravi joined the group", text[2])
        assertEquals("Ravi added \"Dinner\" (₹1,200) · you owe ₹600", text[3])
        assertEquals("You paid Ravi ₹600", text[4])
        assertEquals("Ravi commented on \"Dinner\": \"Thanks!\"", text[5])
        assertEquals("Ravi left the group", text[6])
    }
}
