package io.github.mikan256.flaxiapulse.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ComposerTextTest {
    @Test
    fun detectsStandaloneMentionAndTagTokens() {
        assertEquals(CompletionToken('@', "", 0, 1), activeCompletionToken("@", 1))
        assertEquals(CompletionToken('#', "", 6, 7), activeCompletionToken("hello #", 7))
        assertNull(activeCompletionToken("hello", 5))
        assertNull(activeCompletionToken("#tag", 0))
    }

    @Test
    fun detectsMentionAndTagQueries() {
        val mention = activeCompletionToken("hello @alice_1", 14)
        assertNotNull(mention)
        assertEquals('@', mention!!.kind)
        assertEquals("alice_1", mention.query)
        assertEquals(6, mention.start)
        assertEquals(14, mention.end)

        val tag = activeCompletionToken("#日本語-テスト 次", 8)
        assertNotNull(tag)
        assertEquals('#', tag!!.kind)
        assertEquals("日本語-テスト", tag.query)
        assertEquals(0, tag.start)
        assertEquals(8, tag.end)
    }

    @Test
    fun rejectsTokensNotAtWhitespaceBoundaryAndInvalidMentionChars() {
        assertNull(activeCompletionToken("foo@bar", 8))
        assertNull(activeCompletionToken("https://example.test/#frag", 27))
        assertNull(activeCompletionToken("@foo-bar", 8))
        assertNull(activeCompletionToken("email (@user", 12))
    }

    @Test
    fun clampsCursorAndFindsTokenAtClampedPosition() {
        val token = activeCompletionToken("hi @al", 99)
        assertNotNull(token)
        assertEquals(CompletionToken('@', "al", 3, 6), token)
        assertNull(activeCompletionToken("@al", -5))
    }

    @Test
    fun appliesCompletionWithMarkerAndTrailingSpace() {
        val tagToken = activeCompletionToken("#fo", 3)!!
        val tagEdit = applyCompletion("#fo", 3, tagToken, "flaxia")
        assertEquals("#flaxia ", tagEdit.text)
        assertEquals(8, tagEdit.cursor)

        val mentionToken = activeCompletionToken("hello @al", 9)!!
        val mentionEdit = applyCompletion("hello @al", 9, mentionToken, "alice")
        assertEquals("hello @alice ", mentionEdit.text)
        assertEquals(13, mentionEdit.cursor)
    }

    @Test
    fun preservesAlreadyPrefixedReplacementAndSurroundingText() {
        val token = activeCompletionToken("hi #fo there", 6)!!
        val edit = applyCompletion("hi #fo there", 6, token, "#foo")
        assertEquals("hi #foo there", edit.text)
        assertEquals(7, edit.cursor)

        val mentionToken = activeCompletionToken("@al", 3)!!
        val editPrefixed = applyCompletion("@al", 3, mentionToken, "@alice")
        assertEquals("@alice ", editPrefixed.text)
        assertEquals(7, editPrefixed.cursor)
    }
}
