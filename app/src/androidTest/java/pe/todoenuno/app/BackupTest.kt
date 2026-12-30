package pe.todoenuno.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupTest {
    @Test fun roundTripKeepsEverything() {
        val notes = """[{"id":"a","title":"Título","text":"ñandú \"x\"","updated":1}]"""
        val (files, favorites, quick) = Backup.unpack(Backup.pack(mapOf("quick_notes.json" to notes), setOf("sos", "notes"), "sos,notes"))
        assertEquals(mapOf("quick_notes.json" to notes), files)
        assertEquals(setOf("sos", "notes"), favorites)
        assertEquals("sos,notes", quick)
    }
    @Test fun rejectsForeignAndDamagedFiles() {
        assertTrue(runCatching { Backup.unpack("{}") }.isFailure)
        assertTrue(runCatching { Backup.unpack("hola") }.isFailure)
        assertTrue(runCatching { Backup.unpack(Backup.pack(mapOf("lists.json" to "roto"), emptySet(), null)) }.isFailure)
    }
    @Test fun ignoresUnknownFileNames() {
        val (files, _, _) = Backup.unpack(Backup.pack(mapOf("../otra.json" to "[]"), emptySet(), null))
        assertTrue(files.isEmpty())
    }
}
