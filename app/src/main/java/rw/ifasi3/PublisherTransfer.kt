package rw.ifasi3

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface FileStep {
    data object Choose : FileStep
    data class Export(val people: List<Publisher>, val phones: Boolean = false) : FileStep
    data class Review(val filename: String, val list: PublisherImport,
        val selected: Set<Publisher> = list.newPeople.toSet()) : FileStep
    data class Busy(val label: String) : FileStep
    data class Failure(val reason: String) : FileStep
}

// Keep the review and the exact export snapshot in memory across picker activity recreation.
internal class PublisherTransfer(
    private val records: Records, private val scope: CoroutineScope, private val notify: (String) -> Unit
) {
    private val current = MutableStateFlow<FileStep?>(null)
    val step = current.asStateFlow()

    fun show(next: FileStep?) {
        if (current.value !is FileStep.Busy) current.value = next
    }

    fun read(resolver: ContentResolver, uri: Uri) {
        if (current.value !is FileStep.Choose && current.value !is FileStep.Review) return
        perform("Reading publisher list…", "Could not read this file. Choose a UTF-8 .txt file.") {
            val name = if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                runCatching { resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                } }.getOrNull()
            } else uri.lastPathSegment
            val people = records.people().first()
            val list = checkNotNull(resolver.openInputStream(uri)).use { readPublisherList(it, people) }
            FileStep.Review(name ?: "Publishers.txt", list)
        }
    }

    fun confirm() {
        val review = current.value as? FileStep.Review ?: return
        val count = review.selected.size
        if (count == 0) return
        perform("Adding publishers…", "Could not add the publishers. No names were imported.") {
            records.addPublishers(review.selected.toList())
            notify(if (count == 1) "1 publisher imported" else "$count publishers imported")
            null
        }
    }

    fun export(resolver: ContentResolver, uri: Uri) {
        val request = current.value as? FileStep.Export ?: return
        perform("Saving publisher list…", "Could not save the list. Try another location.") {
            checkNotNull(resolver.openOutputStream(uri, "wt")).bufferedWriter(Charsets.UTF_8).use {
                writePublisherList(request.people, it, request.phones)
            }
            notify("Publisher list saved")
            null
        }
    }

    private fun perform(label: String, failure: String, work: suspend () -> FileStep?) {
        current.value = FileStep.Busy(label)
        scope.launch {
            current.value = try {
                withContext(Dispatchers.IO) { work() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                FileStep.Failure(e.message ?: failure)
            } catch (_: Exception) {
                FileStep.Failure(failure)
            }
        }
    }
}
