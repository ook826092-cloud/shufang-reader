@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.timemachine

// Created by 随身书房 (2026-12-22): M3 #42 阅读位置撤回「时光机」—— 环形栈撤回 / 重做历史。
// 不依赖 Android / Compose，方便 JVM 单测。

/**
 * 阅读位置撤回历史（最多 [capacity] 步，默认 20 步）。
 *
 * 模型：每次显式跳转调用 [pushJump] 记录「从 [from] 跳到 [to]」：
 * - 撤回记录存放 [from]（栈顶为最近一次跳转前的位置）；
 * - [undo] 弹出栈顶并返回要跳回的位置，同时把当前位置压入重做栈；
 * - [redo] 反向操作；
 * - 相邻极近位置（见 [PositionProximity]）自动去重，普通翻页不会污染历史；
 * - 撤回之后再发生新的跳转，会清空重做栈。
 *
 * 内部使用固定容量环形栈：超过 [capacity] 时覆盖最旧的一步，内存与耗时恒定。
 */
class ReadingPositionHistory(
    val capacity: Int = DEFAULT_CAPACITY,
    private val proximity: PositionProximity = PositionProximity()
) {
    private val undoStack = PositionRingStack<ReadingPosition>(capacity)
    private val redoStack = PositionRingStack<ReadingPosition>(capacity)

    /** 历史认为当前所在的位置（最近一次 [pushJump] 的 `to`，或 [undo] / [redo] 的落点）。 */
    var current: ReadingPosition? = null
        private set

    val undoDepth: Int get() = undoStack.size
    val redoDepth: Int get() = redoStack.size
    val canUndo: Boolean get() = undoDepth > 0
    val canRedo: Boolean get() = redoDepth > 0

    /** 下一次 [undo] 将返回的位置（不修改状态），供 UI 预判是否需要展示入口。 */
    val nextUndo: ReadingPosition? get() = undoStack.peek()

    /** 下一次 [redo] 将返回的位置（不修改状态）。 */
    val nextRedo: ReadingPosition? get() = redoStack.peek()

    /**
     * 记录一次从 [from] 到 [to] 的跳转。
     *
     * @return 是否写入了新的撤回记录（起终点极近或与原栈顶重复时返回 false）。
     */
    fun pushJump(from: ReadingPosition, to: ReadingPosition): Boolean {
        if (proximity.isNear(from, to)) {
            current = to
            return false
        }
        val previousOrigin = undoStack.peek()
        if (previousOrigin != from) {
            undoStack.push(from)
        }
        redoStack.clear()
        current = to
        return true
    }

    /** 撤回一步并返回要跳回的位置；没有可撤回记录时返回 null。 */
    fun undo(): ReadingPosition? {
        val target = undoStack.pop() ?: return null
        current?.let { redoStack.push(it) }
        current = target
        return target
    }

    /** 重做一步并返回要前往的位置；没有可重做记录时返回 null。 */
    fun redo(): ReadingPosition? {
        val target = redoStack.pop() ?: return null
        current?.let { undoStack.push(it) }
        current = target
        return target
    }

    /** 清空全部撤回 / 重做记录（切换书籍或退出阅读器时调用）。 */
    fun clear() {
        undoStack.clear()
        redoStack.clear()
        current = null
    }

    /** 撤回栈快照：从最旧到最新。 */
    fun undoHistory(): List<ReadingPosition> = undoStack.toList()

    /** 重做栈快照：从最旧到最新（栈顶为最后一个元素）。 */
    fun redoHistory(): List<ReadingPosition> = redoStack.toList()

    companion object {
        const val DEFAULT_CAPACITY = 20
    }
}

/**
 * 固定容量环形栈：满栈后写入覆盖最旧元素，[pop] 总是弹出最新元素。
 * 空栈 [pop] / [peek] 返回 null。
 */
internal class PositionRingStack<T : Any>(private val capacity: Int) {
    init {
        require(capacity > 0) { "capacity must be positive but was $capacity" }
    }

    private val items = arrayOfNulls<Any>(capacity)
    private var head = 0

    var size: Int = 0
        private set

    fun push(value: T) {
        if (size < capacity) {
            items[(head + size) % capacity] = value
            size += 1
        } else {
            items[head] = value
            head = (head + 1) % capacity
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun pop(): T? {
        if (size == 0) return null
        val index = (head + size - 1) % capacity
        val value = items[index] as T?
        items[index] = null
        size -= 1
        return value
    }

    @Suppress("UNCHECKED_CAST")
    fun peek(): T? {
        if (size == 0) return null
        return items[(head + size - 1) % capacity] as T?
    }

    fun clear() {
        items.fill(null)
        head = 0
        size = 0
    }

    @Suppress("UNCHECKED_CAST")
    fun toList(): List<T> = List(size) { offset ->
        items[(head + offset) % capacity] as T
    }
}
