package com.zsy.wordmemoryapp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

/**
 * 学习统计 ViewModel：使用 viewModelScope + Kotlin 协程加载统计数据，
 * ViewModel 销毁时协程自动取消，避免内存泄漏与页面销毁后的回调。
 */
class StatsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WordStatsRepository(application)

    private val _stats = MutableLiveData(WordStats())
    val stats: LiveData<WordStats> = _stats

    private val _loading = MutableLiveData(false)
    val loading: LiveData<Boolean> = _loading

    private val _error = MutableLiveData<String?>()
    val error: LiveData<String?> = _error

    /** 刷新统计数据；协程内部切换到 Dispatchers.IO 执行数据库查询。 */
    fun refresh() {
        if (_loading.value == true) return
        _loading.value = true
        _error.value = null
        viewModelScope.launch {
            try {
                _stats.value = repository.loadStats()
            } catch (e: Exception) {
                _error.value = "统计数据加载失败：" + (e.message ?: "未知错误")
            } finally {
                _loading.value = false
            }
        }
    }
}
