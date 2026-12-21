package com.timesaver.app

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import java.util.Calendar

/**
 * Reads Android's own foreground-time counters. Usage access is granted by the
 * user in system settings; no screen contents or message contents are read.
 */
object UsageTimeTracker {
    data class DayUsage(
        val dayStartMillis: Long,
        val totalMillis: Long,
        val socialMillis: Long
    )

    fun hasUsageAccess(context: Context): Boolean {
        return runCatching {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            ) == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }

    fun usageSettingsIntent(): Intent =
        Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)

    fun getAppUsageToday(context: Context, packageName: String): Long {
        return queryUsage(context, startOfDay(0), System.currentTimeMillis())[packageName] ?: 0L
    }

    fun getSocialUsageToday(context: Context, socialPackages: Set<String>): Long {
        if (socialPackages.isEmpty()) return 0L
        val usage = queryUsage(context, startOfDay(0), System.currentTimeMillis())
        return socialPackages.sumOf { usage[it] ?: 0L }
    }

    fun getToday(
        context: Context,
        trackedPackages: Set<String>,
        socialPackages: Set<String>
    ): DayUsage {
        val start = startOfDay(0)
        val usage = queryUsage(context, start, System.currentTimeMillis())
        val total = trackedPackages
            .filter { it != context.packageName }
            .sumOf { usage[it] ?: 0L }
        val social = socialPackages.sumOf { usage[it] ?: 0L }
        return DayUsage(start, total, social)
    }

    fun getLastSevenDays(
        context: Context,
        trackedPackages: Set<String>,
        socialPackages: Set<String>
    ): List<DayUsage> {
        return (6 downTo 0).map { offset ->
            val start = startOfDay(offset)
            val end = if (offset == 0) System.currentTimeMillis() else startOfDay(offset - 1) - 1L
            val usage = queryUsage(context, start, end)
            val total = trackedPackages
                .filter { it != context.packageName }
                .sumOf { usage[it] ?: 0L }
            val social = socialPackages.sumOf { usage[it] ?: 0L }
            DayUsage(start, total, social)
        }
    }

    private fun queryUsage(context: Context, start: Long, end: Long): Map<String, Long> {
        if (!hasUsageAccess(context) || end <= start) return emptyMap()
        return runCatching {
            val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            manager.queryAndAggregateUsageStats(start, end)
                ?.mapValues { (_, stats) -> stats.totalTimeInForeground.coerceAtLeast(0L) }
                ?: emptyMap()
        }.getOrDefault(emptyMap())
    }

    private fun startOfDay(daysAgo: Int): Long {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        calendar.add(Calendar.DAY_OF_YEAR, -daysAgo)
        return calendar.timeInMillis
    }
}
