package rw.ifasi3

import java.io.InputStream
import java.io.Writer
import java.nio.charset.CharacterCodingException
import java.text.Normalizer

private val lineBreaks = Regex("[\\t\\r\\n]")
private val whitespace = Regex("\\s+")
private fun String.nameKey() = Normalizer.normalize(trim().replace(whitespace, " "), Normalizer.Form.NFC).lowercase()

internal fun publisherContact(name: String, phone: String): Publisher {
    val fullName = name.trim()
    val number = phone.trim().ifEmpty { null }
    require(fullName.length in 1..100 && fullName.none { it.isISOControl() }) {
        "Enter a name of up to 100 characters on one line."
    }
    require(number == null || (number.length <= 40 && number.any { it.isDigit() } &&
        number.all { it.isDigit() || it in "+() .-" })) {
        "Check the phone number or leave it blank."
    }
    return Publisher(name = fullName, phone = number)
}

// One name per line remains compatible with files written without the optional phone column.
internal fun writePublisherList(people: List<Publisher>, out: Writer, includePhones: Boolean) {
    for (person in people) {
        if (person.archived) continue
        out.write(person.name.replace(lineBreaks, " "))
        if (includePhones && person.phone != null) {
            out.write("\t")
            out.write(person.phone)
        }
        out.write("\n")
    }
}

internal data class PublisherImport(
    val newPeople: List<Publisher>,
    val matches: List<Publisher>,
    val repeated: Int,
    val invalid: Int
)

internal fun readPublisherList(input: InputStream, existing: List<Publisher>): PublisherImport {
    // Bound the read even when the document provider doesn't report a size.
    val bytes = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        require(bytes.size() + n <= 2 * 1024 * 1024) { "Choose a text file up to 2 MB." }
        bytes.write(buffer, 0, n)
    }
    val text = try {
        bytes.toByteArray().decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
    } catch (_: CharacterCodingException) {
        throw IllegalArgumentException("Choose a UTF-8 text file.")
    }
    val known = existing.mapTo(hashSetOf()) { it.name.nameKey() }
    val seen = hashSetOf<Pair<String, String?>>()
    val newPeople = mutableListOf<Publisher>()
    val matches = mutableListOf<Publisher>()
    var repeated = 0
    var invalid = 0
    for (line in text.lineSequence()) {
        if (line.isBlank()) continue
        val contact = try {
            publisherContact(line.substringBefore('\t'), line.substringAfter('\t', ""))
        } catch (_: IllegalArgumentException) {
            invalid++
            continue
        }
        val key = contact.name.nameKey()
        val digits = contact.phone?.filter { it.isDigit() }
        if (!seen.add(key to digits)) {
            repeated++
            continue
        }
        require(seen.size <= 10_000) { "Import up to 10,000 names at a time." }
        // A matching name may belong to another person. Never overwrite a local record.
        if (known.add(key)) newPeople.add(contact) else matches.add(contact)
    }
    require(seen.isNotEmpty()) { "No valid publishers found. Use one full name per line." }
    return PublisherImport(newPeople, matches, repeated, invalid)
}
