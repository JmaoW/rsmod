package org.rsmod.server.admin

import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/** One console line, numbered so the page can ask for "everything after line N". */
data class LogLine(val seq: Long, val text: String, val level: String)

/** The last [capacity] lines of a console, readable from any thread. */
class LogBuffer(private val capacity: Int = 5000) {
    private val lines = ArrayDeque<LogLine>()
    private var next = 1L

    @Synchronized
    fun add(text: String) {
        lines.addLast(LogLine(next++, text, levelOf(text)))
        while (lines.size > capacity) {
            lines.removeFirst()
        }
    }

    /** Lines after [seq], at most [limit] of the newest. */
    @Synchronized
    fun since(seq: Long, limit: Int = 1000): List<LogLine> =
        lines.filter { it.seq > seq }.takeLast(limit)

    @Synchronized
    fun clear() {
        lines.clear()
    }

    companion object {
        private val LEVEL = Regex("""^\d\d:\d\d:\d\d \[(ERROR|WARN|INFO|DEBUG|TRACE)]""")

        /**
         * The logback level in a server line (`HH:mm:ss [LEVEL] - ...`); stack traces count as
         * errors.
         */
        fun levelOf(text: String): String {
            LEVEL.find(text)?.let {
                return it.groupValues[1]
            }
            val trimmed = text.trimStart()
            return when {
                trimmed.startsWith("at ") || trimmed.startsWith("Caused by") -> "ERROR"
                trimmed.startsWith("Exception in thread") -> "ERROR"
                else -> "INFO"
            }
        }
    }
}

/**
 * Follows a log file the server writes to (its stdout and stderr are redirected there, so the
 * server keeps running and logging when the panel is closed), feeding new lines into [buffer].
 */
class LogTailer(
    private val file: Path,
    private val buffer: LogBuffer,
    private val fromStart: Boolean,
) {
    @Volatile private var running = true
    private val thread = Thread(::run, "log-tail").apply { isDaemon = true }

    fun start() {
        thread.start()
    }

    fun stop() {
        running = false
        thread.interrupt()
    }

    private fun run() {
        var position = if (fromStart || !Files.exists(file)) 0L else Files.size(file)
        val pending = StringBuilder()
        while (running) {
            try {
                if (Files.exists(file)) {
                    RandomAccessFile(file.toFile(), "r").use { raf ->
                        val length = raf.length()
                        if (length < position) {
                            position = 0
                        }
                        if (length > position) {
                            raf.seek(position)
                            val bytes =
                                ByteArray((length - position).toInt().coerceAtMost(MAX_READ))
                            raf.readFully(bytes)
                            position += bytes.size
                            pending.append(String(bytes, StandardCharsets.UTF_8))
                            var newline = pending.indexOf("\n")
                            while (newline >= 0) {
                                buffer.add(pending.substring(0, newline).trimEnd('\r'))
                                pending.delete(0, newline + 1)
                                newline = pending.indexOf("\n")
                            }
                        }
                    }
                }
                Thread.sleep(POLL_MILLIS)
            } catch (_: InterruptedException) {
                return
            } catch (_: Exception) {
                try {
                    Thread.sleep(POLL_MILLIS)
                } catch (_: InterruptedException) {
                    return
                }
            }
        }
    }

    private companion object {
        const val POLL_MILLIS = 300L
        const val MAX_READ = 1 shl 20
    }
}
