package rw.ifasi3

import java.io.StringWriter
import org.junit.Assert.*
import org.junit.Test

class PublisherTextTest {
    private val alice = Publisher(name = "Élise Mutoni", phone = "+250 078 100 200")
    private val bob = Publisher(name = "Bosco Keza")

    @Test fun exportsOnlyActiveNamesUnlessPhonesRequested() {
        val people = listOf(alice, bob, Publisher(name = "Former", archived = true, phone = "01234"))
        val names = StringWriter()
        writePublisherList(people, names, false)
        assertEquals("Élise Mutoni\nBosco Keza\n", names.toString())
        val contacts = StringWriter()
        writePublisherList(people, contacts, true)
        assertEquals("Élise Mutoni\t+250 078 100 200\nBosco Keza\n", contacts.toString())
        val review = readPublisherList(contacts.toString().byteInputStream(), emptyList())
        assertEquals(listOf(alice, bob), review.newPeople)
        assertTrue(review.matches.isEmpty())
    }

    @Test fun repeatedLinesSkippedAndSameNamesWithDifferentNumbersReviewed() {
        val text = "\uFEFF  Aline  \t0780001\r\nALINE\t078 0001\n\nAline\t0780002\n" +
            "E\u0301LISE   Mutoni\nBosco Keza\n"
        val review = readPublisherList(text.byteInputStream(), listOf(alice, bob.copy(archived = true)))
        assertEquals(listOf(Publisher(name = "Aline", phone = "0780001")), review.newPeople)
        assertEquals(1, review.repeated)
        assertEquals(3, review.matches.size)
        assertEquals("0780002", review.matches.first().phone)
        assertEquals(0, review.invalid)
    }

    @Test fun invalidRowsAreReportedAndDoNotSilentlyBecomeContacts() {
        val text = "Good name\n\t0777\nOther\tbad number\n" + "x".repeat(101)
        val result = readPublisherList(text.byteInputStream(), emptyList())
        assertEquals("Good name", result.newPeople.single().name)
        assertEquals(3, result.invalid)
        assertNull(publisherContact(" Name ", " ").phone)
        assertEquals("0780 000 001", publisherContact("Name", " 0780 000 001 ").phone)
        assertThrows(IllegalArgumentException::class.java) { publisherContact(" ", "000") }
        assertThrows(IllegalArgumentException::class.java) { publisherContact("Two\nLines", "") }
    }

    @Test fun emptyMalformedOrOversizedDocumentsFailBeforeReview() {
        for (bytes in listOf(byteArrayOf(), byteArrayOf(65, -1), ByteArray(2 * 1024 * 1024 + 1))) {
            assertThrows(IllegalArgumentException::class.java) { readPublisherList(bytes.inputStream(), emptyList()) }
        }
    }
}
