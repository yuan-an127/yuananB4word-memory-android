package com.zsy.wordmemoryapp

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

/** 学习统计数据，由 Kotlin 协程仓库在 IO 线程查询生成。 */
data class WordStats(
    val total: Int = 0,
    val mastered: Int = 0,
    val due: Int = 0,
    val reviewed: Int = 0,
    val known: Int = 0,
    val todayReviewed: Int = 0
) {
    /** 记住率：历史复习中“记得”的占比。 */
    val accuracyPercent: Int
        get() = if (reviewed == 0) 0 else (known * 100 / reviewed).coerceIn(0, 100)

    /** 掌握率：已掌握单词占总数的比例。 */
    val masteryPercent: Int
        get() = if (total == 0) 0 else (mastered * 100 / total).coerceIn(0, 100)
}

/**
 * 协程版统计仓库：使用 suspend + withContext(Dispatchers.IO) 访问 Room，
 * 避免主线程阻塞，并保证所有 DAO 调用都在 IO 线程执行。
 */
class WordStatsRepository(context: Context) {

    private val dao: WordDao = AppDatabase.getInstance(context.applicationContext).wordDao()

    suspend fun loadStats(): WordStats = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        WordStats(
            total = dao.countWords(),
            mastered = dao.countWordsByState(Word.STATE_MASTERED),
            due = dao.countDueWords(now),
            reviewed = dao.countCompletedReviews(),
            known = dao.countKnownReviews(),
            todayReviewed = dao.countReviewsSince(startOfDay)
        )
    }
}
