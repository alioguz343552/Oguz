package com.oguz.cevapasistani

import android.content.Context
import android.os.Process.THREAD_PRIORITY_BACKGROUND
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Modeli telefonda çalıştıran llama.cpp sunucusu. Yalnızca telefonun içinden (127.0.0.1) ve her
 * açılışta değişen bir anahtarla erişilir. Bütün çağrılar aynı arka plan iş parçacığından yapılmalı.
 */
class LocalEngine(context: Context) {
    private val libraries = File(context.applicationInfo.nativeLibraryDir)
    private val store = ModelStore(context)
    private var server: Server? = null

    private class Server(val process: Process, val url: String, val key: String)

    fun suggest(chat: Chat, notes: String): List<String> {
        if (!store.isReady) throw ReplyException("Önce Cevap Asistanı uygulamasından yapay zekâyı indir.")
        return try {
            val running = server?.takeIf { it.process.isAlive } ?: start().also { server = it }
            ReplyPrompt.parse(post(running, ReplyPrompt.request(chat, notes)))
        } catch (e: IOException) {
            stop()
            throw ReplyException("Yapay zekâ çalışamadı. Açık uygulamaları kapatıp tekrar dene.", e)
        }
    }

    /** Modelin kullandığı belleği geri verir. */
    fun stop() {
        server?.process?.destroyForcibly()
        server = null
    }

    private fun start(): Server {
        val port = ServerSocket(0, 1, InetAddress.getByName(HOST)).use { it.localPort }
        val key = UUID.randomUUID().toString()
        val process = ProcessBuilder(
            File(libraries, "libllama-server.so").path,
            "--model", store.file.path,
            "--host", HOST, "--port", port.toString(),
            "--ctx-size", "4096", "--parallel", "1", "--threads", "4",
            // Repack ağırlıkların ikinci bir kopyasını tutar: 0,5 yerine 3 GB özel bellek.
            "--no-repack", "--cache-ram", "0", "--no-ui", "--offline",
        ).redirectErrorStream(true).apply {
            environment()["LD_LIBRARY_PATH"] = libraries.path
            environment()["LLAMA_API_KEY"] = key // komut satırında görünmesin
        }.start()
        // Çıktı okunmazsa boru dolar ve sunucu takılır. İçinde sohbet olabileceği için kaydedilmez.
        thread(isDaemon = true) {
            android.os.Process.setThreadPriority(THREAD_PRIORITY_BACKGROUND)
            runCatching { process.inputStream.use { input -> while (input.read(ByteArray(4096)) >= 0) Unit } }
        }
        val started = Server(process, "http://$HOST:$port", key)
        try {
            waitUntilReady(started)
        } catch (e: Exception) {
            process.destroyForcibly()
            throw e
        }
        return started
    }

    private fun waitUntilReady(server: Server) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(START_TIMEOUT_S)
        while (System.nanoTime() < deadline) {
            if (!server.process.isAlive) throw IOException("Sunucu kapandı: ${server.process.exitValue()}")
            val ready = try {
                (URL("${server.url}/health").openConnection() as HttpURLConnection).run {
                    connectTimeout = 1_000
                    readTimeout = 5_000
                    responseCode == HttpURLConnection.HTTP_OK // yüklenirken 503
                }
            } catch (e: IOException) {
                false
            }
            if (ready) return
            Thread.sleep(250)
        }
        throw IOException("Sunucu zamanında açılmadı")
    }

    private fun post(server: Server, body: JSONObject): String =
        (URL("${server.url}/v1/chat/completions").openConnection() as HttpURLConnection).run {
            connectTimeout = 5_000
            readTimeout = REPLY_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer ${server.key}")
            outputStream.use { it.write(body.toString().toByteArray()) }
            if (responseCode != HttpURLConnection.HTTP_OK) throw IOException("Sunucu hatası $responseCode")
            inputStream.bufferedReader().use { it.readText() }
        }

    private companion object {
        const val HOST = "127.0.0.1"
        const val START_TIMEOUT_S = 90L
        const val REPLY_TIMEOUT_MS = 180_000
    }
}
