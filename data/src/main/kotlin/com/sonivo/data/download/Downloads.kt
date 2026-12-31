package com.sonivo.data.download

import android.content.Context
import android.net.Uri
import android.os.StatFs
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.sonivo.core.model.*
import com.sonivo.core.network.BusyException
import com.sonivo.data.db.DownloadDao
import com.sonivo.data.db.DownloadEntity
import com.sonivo.data.db.toModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Starts the background work; replaced by a fake in tests. */
fun interface DownloadScheduler { fun schedule() }

@Singleton
class DownloadFiles @Inject constructor(@ApplicationContext context: Context) {
    val dir: File = File(context.filesDir, "downloads").apply { mkdirs() }
    // Track ids come from the provider, so they are hashed instead of being used as file names.
    private fun name(trackId: String) = MessageDigest.getInstance("SHA-256").digest(trackId.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
    fun partial(trackId: String) = File(dir, name(trackId) + ".part")
    fun final(trackId: String) = File(dir, name(trackId) + ".audio")
    fun freeBytes(): Long = StatFs(dir.path).availableBytes
    fun delete(trackId: String) { partial(trackId).delete(); final(trackId).delete() }
}

@Singleton
class DownloadRepositoryImpl @Inject constructor(private val dao: DownloadDao, private val files: DownloadFiles, private val scheduler: DownloadScheduler) : DownloadRepository {
    private val now get() = System.currentTimeMillis()
    override fun downloads() = dao.all().map { l -> l.map { it.toModel() } }
    override fun status(trackId: String) = dao.row(trackId).map { it?.toModel() }
    /** Finished once begun: a row without a worker would wait for ever, a file without a row would never be deleted. */
    override suspend fun enqueue(trackIds: List<String>) = withContext(NonCancellable) {
        val t = now
        dao.insert(trackIds.mapIndexed { i, id -> DownloadEntity(id, DownloadStatus.QUEUED, 0, 0, null, null, t + i, t) })
        trackIds.forEach { dao.move(it, listOf(DownloadStatus.FAILED, DownloadStatus.PAUSED), DownloadStatus.QUEUED, t) }
        scheduler.schedule()
    }
    override suspend fun pause(trackId: String) { dao.move(trackId, ACTIVE, DownloadStatus.PAUSED, now) }
    override suspend fun resume(trackId: String) { dao.move(trackId, STOPPED, DownloadStatus.QUEUED, now); scheduler.schedule() }
    override suspend fun pauseAll() { dao.moveAll(ACTIVE, DownloadStatus.PAUSED, now) }
    override suspend fun resumeAll() { dao.moveAll(listOf(DownloadStatus.PAUSED), DownloadStatus.QUEUED, now); scheduler.schedule() }
    override suspend fun retryFailed() { dao.moveAll(listOf(DownloadStatus.FAILED), DownloadStatus.QUEUED, now); scheduler.schedule() }
    override suspend fun remove(trackId: String) = withContext(NonCancellable + Dispatchers.IO) { dao.delete(trackId); files.delete(trackId) }
    override suspend fun removeAll() = withContext(NonCancellable + Dispatchers.IO) { val all = dao.snapshot(); dao.deleteAll(); all.forEach { files.delete(it.trackId) } }
    override suspend fun forgetMissing() = withContext(Dispatchers.IO) {
        dao.snapshot().filter { it.status == DownloadStatus.COMPLETED && it.path?.let(::File)?.exists() != true }.forEach { dao.delete(it.trackId) }
        // The files are listed first: whatever is stored later has its row by then.
        val stored = files.dir.listFiles().orEmpty(); val rows = dao.snapshot()
        val wanted = rows.flatMap { listOf(files.partial(it.trackId).name, files.final(it.trackId).name) }.toSet()
        stored.filter { it.name !in wanted }.forEach { it.delete() }
        if (rows.any { it.status in ACTIVE }) scheduler.schedule()
    }
    override suspend fun localPath(trackId: String) = dao.get(trackId)?.path
    override suspend fun freeBytes() = withContext(Dispatchers.IO) { files.freeBytes() }

    private companion object {
        val ACTIVE = listOf(DownloadStatus.QUEUED, DownloadStatus.RUNNING)
        val STOPPED = listOf(DownloadStatus.PAUSED, DownloadStatus.FAILED)
    }
}

/** Works through the queue one track at a time. All state is in the database, so it can stop and continue anywhere. */
@OptIn(UnstableApi::class)
class DownloadRunner(
    private val dao: DownloadDao,
    private val files: DownloadFiles,
    private val stream: suspend (String) -> StreamResult,
    private val source: DataSource.Factory,
    private val retryDelayMs: Long = 2_000,
    private val reserveBytes: Long = 50_000_000,
    private val freeBytes: () -> Long = files::freeBytes,
) {
    private class Fail(val error: DownloadError) : Exception()
    private val now get() = System.currentTimeMillis()

    /** Returns the titles count of finished tracks. */
    suspend fun run(onProgress: suspend (DownloadEntity) -> Unit = {}): Int {
        var finished = 0
        while (true) {
            val next = dao.next() ?: return finished
            if (next.status != DownloadStatus.RUNNING && dao.move(next.trackId, listOf(DownloadStatus.QUEUED), DownloadStatus.RUNNING, now) == 0) continue
            onProgress(next)
            try {
                if (download(next, onProgress)) finished++
            } catch (e: Fail) {
                dao.fail(next.trackId, e.error, now)
            }
        }
    }

    private suspend fun download(item: DownloadEntity, onProgress: suspend (DownloadEntity) -> Unit): Boolean {
        var attempt = 0
        while (true) {
            try {
                return transfer(item, onProgress)
            } catch (e: CancellationException) {
                throw e
            } catch (_: BusyException) {
                if (++attempt >= 3) throw Fail(DownloadError.NETWORK)
                delay(retryDelayMs * attempt)
            } catch (_: CatalogException) {
                throw Fail(DownloadError.UNAVAILABLE)
            } catch (e: IOException) {
                if (freeBytes() < reserveBytes / 10) throw Fail(DownloadError.STORAGE_FULL)
                if (e is HttpDataSource.InvalidResponseCodeException && e.responseCode in setOf(401, 403)) throw Fail(DownloadError.NOT_PERMITTED)
                if (e is HttpDataSource.InvalidResponseCodeException && e.responseCode in setOf(404, 410)) throw Fail(DownloadError.UNAVAILABLE)
                // The partial file no longer matches what the server has: start again.
                if (e is HttpDataSource.InvalidResponseCodeException && e.responseCode == 416) withContext(Dispatchers.IO) { files.partial(item.trackId).delete() }
                if (++attempt >= 3) throw Fail(DownloadError.NETWORK)
                delay(retryDelayMs * attempt)
            }
        }
    }

    private suspend fun transfer(item: DownloadEntity, onProgress: suspend (DownloadEntity) -> Unit): Boolean = withContext(Dispatchers.IO) {
        val url = when (val r = stream(item.trackId)) {
            is StreamResult.Unavailable -> throw Fail(DownloadError.UNAVAILABLE)
            is StreamResult.Available -> if (r.downloadable) r.url else throw Fail(DownloadError.NOT_PERMITTED)
        }
        val part = files.partial(item.trackId)
        val start = part.length()
        val input = source.createDataSource()
        try {
            val length = input.open(DataSpec.Builder().setUri(Uri.parse(url)).setPosition(start).build())
            val total = if (length == C.LENGTH_UNSET.toLong()) 0 else start + length
            if (length > 0 && freeBytes() < length + reserveBytes) throw Fail(DownloadError.STORAGE_FULL)
            var done = start
            if (dao.progress(item.trackId, done, total, now) == 0) return@withContext stopped(item.trackId)
            FileOutputStream(part, true).use { out ->
                val buffer = ByteArray(64 * 1024)
                var reported = now
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buffer, 0, buffer.size)
                    if (n == C.RESULT_END_OF_INPUT) break
                    out.write(buffer, 0, n)
                    done += n
                    if (now - reported > 400) {
                        reported = now
                        if (dao.progress(item.trackId, done, total, now) == 0) return@withContext stopped(item.trackId)
                        onProgress(item.copy(bytesDone = done, bytesTotal = total))
                    }
                }
                out.fd.sync()
            }
            if (total > 0 && done != total) throw IOException("Expected $total bytes, got $done")
            val target = files.final(item.trackId)
            if (!part.renameTo(target)) throw IOException("Couldn't store the download")
            if (dao.complete(item.trackId, done, target.path, now) == 0) { target.renameTo(part); return@withContext stopped(item.trackId) }
            true
        } finally {
            input.close()
        }
    }

    /** Paused or cancelled meanwhile. A cancelled download must not leave its partial file behind. */
    private suspend fun stopped(trackId: String): Boolean {
        if (dao.get(trackId) == null) files.delete(trackId)
        return false
    }
}
