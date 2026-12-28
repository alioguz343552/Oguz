package com.oguz.cevapasistani

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Telefonda çalışan yapay zekâ modelinin dosyası. Docker Hub'dan hesap gerekmeden indirilir. */
class ModelStore(context: Context) {
    // Önbellek veya paylaşılan depolama değil: sistem silmesin, başka uygulama değiştiremesin.
    private val dir = File(context.noBackupFilesDir, "model").apply { mkdirs() }
    private val partial = File(dir, "$SHA256.part")
    val file = File(dir, "$SHA256.gguf")

    val isReady get() = file.exists()

    /** Kaldığı yerden devam eder. Bloklar; arka planda çağır. */
    fun download(onProgress: (Long) -> Unit) {
        if (isReady) return
        val missing = SIZE - partial.length()
        if (dir.usableSpace < missing + SPARE_BYTES) {
            throw NotEnoughSpaceException((missing + SPARE_BYTES - dir.usableSpace))
        }
        if (missing > 0) fetch(onProgress)
        if (sha256(partial) != SHA256) {
            partial.delete()
            throw IOException("İndirilen dosya bozuk")
        }
        if (!partial.renameTo(file)) throw IOException("Dosya kaydedilemedi")
    }

    private fun fetch(onProgress: (Long) -> Unit) {
        val offset = partial.length()
        val connection = openBlob(offset)
        try {
            val resumed = connection.responseCode == HttpURLConnection.HTTP_PARTIAL
            if (!resumed && connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Sunucu hatası ${connection.responseCode}")
            }
            var done = if (resumed) offset else 0L
            connection.inputStream.use { input ->
                FileOutputStream(partial, resumed).use { output ->
                    val buffer = ByteArray(1 shl 18)
                    while (true) {
                        if (Thread.interrupted()) throw InterruptedException()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        done += count
                        onProgress(done)
                    }
                }
            }
            if (done != SIZE) throw IOException("İndirme yarıda kesildi")
        } finally {
            connection.disconnect()
        }
    }

    private fun openBlob(offset: Long): HttpURLConnection {
        val token = open("https://auth.docker.io/token?service=registry.docker.io&scope=repository:$REPOSITORY:pull")
            .inputStream.bufferedReader().use { JSONObject(it.readText()).getString("token") }
        val registry = open("https://registry-1.docker.io/v2/$REPOSITORY/blobs/sha256:$SHA256").apply {
            // Yönlendirilen depolama sunucusuna Authorization başlığı gitmemeli.
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
        }
        val location = registry.getHeaderField("Location")
            ?: throw IOException("Sunucu hatası ${registry.responseCode}")
        registry.disconnect()
        return open(location).apply { if (offset > 0) setRequestProperty("Range", "bytes=$offset-") }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 20_000
        readTimeout = 30_000
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        // ai/gemma3:4B-Q4_K_M
        private const val REPOSITORY = "ai/gemma3"
        private const val SHA256 = "04a43a22e8d2003deda5acc262f68ec1005fa76c735a9962a8c77042a74a7d19"
        const val SIZE = 2_489_894_016L
        private const val SPARE_BYTES = 500_000_000L
    }
}

class NotEnoughSpaceException(val missingBytes: Long) : IOException()
