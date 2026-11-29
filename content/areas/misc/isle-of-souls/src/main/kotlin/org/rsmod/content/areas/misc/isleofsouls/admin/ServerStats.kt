package org.rsmod.content.areas.misc.isleofsouls.admin

/**
 * How the game cycle is doing, measured from the start to the end of each cycle on the game thread
 * and read by the control API's status call from any thread (so status still answers when the game
 * thread is stuck: [lastCycleEndNanos] then stops moving).
 */
class ServerStats(private val nanoTime: () -> Long = System::nanoTime) {
    private val recent = LongArray(WINDOW)
    private var recentCount = 0
    private var recentIndex = 0
    private var cycleStart = 0L
    private var inCycle = false

    @Volatile
    var cycles: Long = 0
        private set

    @Volatile
    var overruns: Long = 0
        private set

    @Volatile
    var playersOnline: Int = 0
        private set

    @Volatile
    var lastCycleEndNanos: Long = 0
        private set

    @Volatile private var snapshot = TickTimes(0.0, 0.0)

    val startedAtMillis: Long = System.currentTimeMillis()

    /** Game thread, at the start of a cycle. */
    fun cycleStarted() {
        cycleStart = nanoTime()
        inCycle = true
    }

    /** Game thread, at the end of a cycle. */
    fun cycleEnded(players: Int) {
        if (!inCycle) {
            return
        }
        inCycle = false
        val end = nanoTime()
        val elapsed = end - cycleStart
        recent[recentIndex] = elapsed
        recentIndex = (recentIndex + 1) % WINDOW
        if (recentCount < WINDOW) {
            recentCount++
        }
        if (elapsed > CYCLE_NANOS) {
            overruns++
        }
        cycles++
        playersOnline = players
        lastCycleEndNanos = end
        var total = 0L
        var max = 0L
        for (i in 0 until recentCount) {
            total += recent[i]
            max = maxOf(max, recent[i])
        }
        snapshot = TickTimes(averageMillis = total / recentCount / 1e6, maxMillis = max / 1e6)
    }

    /** The average and longest cycle over the last [WINDOW] cycles. */
    fun tickTimes(): TickTimes = snapshot

    /** Milliseconds since the last cycle ended, or `null` before the first one. */
    fun millisSinceLastCycle(): Long? {
        val last = lastCycleEndNanos
        return if (last == 0L) null else (nanoTime() - last) / 1_000_000
    }

    data class TickTimes(val averageMillis: Double, val maxMillis: Double)

    companion object {
        /** About a minute of cycles. */
        const val WINDOW = 100
        const val CYCLE_NANOS = 600_000_000L
    }
}
