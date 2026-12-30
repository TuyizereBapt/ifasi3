package rw.ifasi3

import java.io.StringWriter
import org.junit.Assert.*
import org.junit.Test

class PublisherTextTest {
    private val alice = Publisher(name = "Élise Mutoni", phone = "+250 078 100 200")
    private val bob = Publisher(name = "Bosco Keza")

    @Test fun listPreviewCollapsesWhitespaceAndOmitsBlankNotes() {
        assertNull(publisherDetailsPreview(null))
        assertNull(publisherDetailsPreview("  \n\t"))
        assertEquals("Morning visits only", publisherDetailsPreview(" Morning\n visits\t only "))
    }

    @Test fun listPreviewFitsFiftyCharactersIncludingEllipsis() {
        val prefix = "a".repeat(48) + "😀"
        assertEquals(prefix, publisherDetailsPreview(prefix))
        assertEquals(prefix + "b", publisherDetailsPreview(prefix + "b"))
        assertEquals(prefix + "…", publisherDetailsPreview(prefix + "bc"))
    }

    @Test fun exportKeepsAllColumnsEvenWhenFieldsAreMissingOrDisabled() {
        val people = listOf(alice.copy(otherDetails = "Morning"), bob, alice.copy(archived = true))
        fun export(phones: Boolean, details: Boolean) = StringWriter().also {
            writePublisherList(people, it, phones, details)
        }.toString()
        val header = "Name,Phone number,Other details\n"
        assertEquals(header + "Élise Mutoni,,\nBosco Keza,,\n", export(false, false))
        assertEquals(header + "Élise Mutoni,+250 078 100 200,\nBosco Keza,,\n", export(true, false))
        assertEquals(header + "Élise Mutoni,,Morning\nBosco Keza,,\n", export(false, true))
        assertEquals(header + "Élise Mutoni,+250 078 100 200,Morning\nBosco Keza,,\n", export(true, true))
    }

    @Test fun csvRoundTripPreservesQuotesCommasLeadingZeroesAndMultilineDetails() {
        val notes = "Call, then say \"Hello\"\nBring a map\tGate 3\r\nPath C:\\new\\test 😀 " + "x".repeat(60)
        val people = listOf(alice.copy(name = "Mutoni, Élise", otherDetails = notes), bob,
            Publisher(name = "Chantal", phone = "0780000001"), Publisher(name = "Daniel", otherDetails = "Saturdays"))
        val output = StringWriter()
        writePublisherList(people, output, includePhones = true, includeDetails = true)
        assertTrue(output.toString().contains("\"Mutoni, Élise\",+250 078 100 200,\"Call, then say \"\"Hello\"\""))
        assertEquals(people, readPublisherList(output.toString().byteInputStream(), emptyList()).newPeople)
    }

    @Test fun mapsHeadersByNameAndReadsBlankOrMissingOptionalValuesAsNull() {
        val csv = "\uFEFFOther details,NAME,Phone number\r\n\"Call, please\",Amy,\r\n,Bosco Keza\r\n"
        val review = readPublisherList(csv.byteInputStream(), emptyList())
        assertEquals(listOf(Publisher(name = "Amy", otherDetails = "Call, please"), bob), review.newPeople)
        assertEquals(listOf(bob), readPublisherList("Full name\nBosco Keza".byteInputStream(), emptyList()).newPeople)
    }

    @Test fun rejectsMissingAmbiguousOrEmptyHeaders() {
        for (text in listOf("Alice,0777,Note\nBob,,", "Phone number,Other details\n0777,x",
            "Name,Name\nAlice,Bob", "Name,Phone number,Other details\n")) {
            assertThrows(IllegalArgumentException::class.java) { readPublisherList(text.byteInputStream(), emptyList()) }
        }
    }

    @Test fun detailsAreOptionalAndPreserveLineBreaks() {
        assertNull(publisherContact("Aline", "").otherDetails)
        assertNull(publisherContact("Aline", "", "  \n ").otherDetails)
        assertEquals("Line one\nLine two", publisherContact("Aline", "", " Line one\nLine two ").otherDetails)
    }

    @Test fun firstValidNameWinsRegardlessOfPhoneOrNotesAndExistingNamesAreSkipped() {
        val csv = "Name,Phone number,Other details\nAline,bad,Invalid\n  Aline  ,0780001,Morning\n" +
            "ALINE,0780002,Evening\nAline,,\nE\u0301LISE   Mutoni,0999,Changed\nBosco Keza,,New details\n"
        val review = readPublisherList(csv.byteInputStream(), listOf(alice.name, bob.name))
        assertEquals(listOf(Publisher(name = "Aline", phone = "0780001", otherDetails = "Morning")), review.newPeople)
        assertEquals(4, review.duplicates)
        assertEquals(1, review.invalid)
        val allKnown = readPublisherList("Name\nBOSCO KEZA".byteInputStream(), listOf(bob.name))
        assertTrue(allKnown.newPeople.isEmpty())
        assertEquals(1, allKnown.duplicates)
    }

    @Test fun invalidRowsAreReportedAndDoNotSilentlyBecomeContacts() {
        val text = "Name,Phone number,Other details\nGood name,,\n,0777,\nOther,bad number,\n" + "x".repeat(101)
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
