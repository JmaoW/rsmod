package org.rsmod.content.areas.misc.isleofsouls.admin

import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Hands work from the control API's HTTP threads to the game thread, which runs it at the start of
 * the next cycle ([drain]). Everything that touches players, teams or settings goes through here,
 * exactly like a `::` command would.
 */
class GameThreadQueue {
    private val tasks = ConcurrentLinkedQueue<Runnable>()

    /** Queues [block] for the game thread; the future completes with its result. */
    fun <T> submit(block: () -> T): CompletableFuture<T> {
        val future = CompletableFuture<T>()
        tasks += Runnable {
            try {
                future.complete(block())
            } catch (t: Throwable) {
                future.completeExceptionally(t)
            }
        }
        return future
    }

    /**
     * Queues [block] and waits for it. Throws [AdminApiException] if the game thread does not get
     * to it within [timeoutMillis] (it may be stuck, or the server is still starting).
     */
    fun <T> call(timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS, block: () -> T): T =
        await(submit(block), timeoutMillis)

    /** Runs everything queued so far. Game thread only. */
    fun drain() {
        while (true) {
            val task = tasks.poll() ?: return
            task.run()
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MILLIS = 10_000L

        /**
         * Waits for [future], turning failures into an [AdminApiException] with a readable reason.
         */
        fun <T> await(future: CompletableFuture<T>, timeoutMillis: Long): T =
            try {
                future.get(timeoutMillis, TimeUnit.MILLISECONDS)
            } catch (_: TimeoutException) {
                throw AdminApiException(
                    status = 503,
                    message =
                        "the game thread did not answer within ${timeoutMillis / 1000} seconds",
                )
            } catch (e: ExecutionException) {
                val cause = e.cause ?: e
                if (cause is AdminApiException) {
                    throw cause
                }
                throw AdminApiException(status = 400, message = cause.message ?: cause.toString())
            }
    }
}

/** A refused or failed control API request; [message] is shown in the admin panel. */
class AdminApiException(val status: Int, override val message: String) : RuntimeException(message)
