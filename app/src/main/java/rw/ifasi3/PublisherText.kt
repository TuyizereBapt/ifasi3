package rw.ifasi3

import java.io.InputStream
import java.io.Writer
import java.nio.charset.CharacterCodingException
import java.text.Normalizer
import org.apache.commons.csv.CSVFormat
import org.apache.commons.csv.CSVPrinter

private val whitespace = Regex("\\s+")
internal fun String.publisherNameKey() = Normalizer.normalize(trim().replace(whitespace, " "), Normalizer.Form.NFC).lowercase()

internal fun publisherContact(name: String, phone: String, otherDetails: String = ""): Publisher {
    val fullName = name.trim()
    val number = phone.trim().ifEmpty { null }
    require(fullName.length in 1..100 && fullName.none { it.isISOControl() }) {
        "Enter a name of up to 100 characters on one line."
    }
    require(number == null || (number.length <= 40 && number.any { it.isDigit() } &&
        number.all { it.isDigit() || it in "+() .-" })) {
        "Check the phone number or leave it blank."
    }
    return Publisher(name = fullName, phone = number, otherDetails = otherDetails.trim().ifEmpty { null })
}

internal const val PUBLISHER_HEADER = "Name,Phone number,Other details"
private val publisherCsv = CSVFormat.DEFAULT.builder().setRecordSeparator("\n").build()

internal fun writePublisherList(
    people: List<Publisher>, out: Writer, includePhones: Boolean, includeDetails: Boolean
) {
    val csv = CSVPrinter(out, publisherCsv)
    csv.printRecord(PUBLISHER_HEADER.split(','))
    for (person in people) {
        if (person.archived) continue
        csv.printRecord(
            person.name,
            if (includePhones) person.phone.orEmpty() else "",
            if (includeDetails) person.otherDetails.orEmpty() else ""
        )
    }
}

internal data class PublisherImport(
    val newPeople: List<Publisher>,
    val duplicates: Int,
    val invalid: Int
)

private fun headerKey(label: String): String = when (val key = label.trim().lowercase().replace(whitespace, " ")) {
    "full name" -> "name"
    "phone" -> "phone number"
    else -> key
}

internal fun readPublisherList(input: InputStream, existingNames: List<String>): PublisherImport {
    // Bound the read even when the document provider doesn't report a size.
    val bytes = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        require(bytes.size() + n <= 2 * 1024 * 1024) { "Choose a CSV file up to 2 MB." }
        bytes.write(buffer, 0, n)
    }
    val text = try {
        bytes.toByteArray().decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
    } catch (_: CharacterCodingException) {
        throw IllegalArgumentException("Choose a UTF-8 CSV file.")
    }
    val known = existingNames.mapTo(hashSetOf()) { it.publisherNameKey() }
    val newPeople = mutableListOf<Publisher>()
    var duplicates = 0
    var invalid = 0
    publisherCsv.parse(text.reader()).use { csv ->
        val rows = csv.iterator()
        val headerError = "Use a CSV with these column names in the first row: $PUBLISHER_HEADER."
        require(rows.hasNext()) { headerError }
        val columns = rows.next().map(::headerKey)
        val name = columns.indexOf("name")
        val phone = columns.indexOf("phone number")
        val details = columns.indexOf("other details")
        require(name >= 0 && columns.distinct().size == columns.size) { headerError }
        for (row in rows) {
            if (row.all { it.isBlank() }) continue
            fun field(index: Int) = if (index in 0 until row.size()) row[index] else ""
            val contact = try {
                require(row.size() <= columns.size)
                publisherContact(field(name), field(phone), field(details))
            } catch (_: IllegalArgumentException) {
                invalid++
                continue
            }
            if (!known.add(contact.name.publisherNameKey())) {
                duplicates++
                continue
            }
            require(newPeople.size < 10_000) { "Import up to 10,000 names at a time." }
            newPeople.add(contact)
        }
    }
    require(newPeople.isNotEmpty() || duplicates > 0) { "No valid publishers found. Check the Name column." }
    return PublisherImport(newPeople, duplicates, invalid)
}
