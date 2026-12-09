package com.grape.play

import kotlinx.coroutines.flow.MutableStateFlow

/** Trạng thái quét theo từng nguồn (xem [ScanState]); chỉ trong RAM — nguồn chưa quét lần này hiện là "Bản đã lưu". */
object SourceState {
    val map = MutableStateFlow<Map<String, ScanState.State>>(emptyMap())
    fun set(id: String, st: ScanState.State) { map.value = map.value + (id to st) }
    fun get(id: String): ScanState.State = map.value[id] ?: ScanState.State.IDLE
}
