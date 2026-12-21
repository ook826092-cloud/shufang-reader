package app.shufang.reader.ui.reader

import app.shufang.reader.ui.reader.engine.PageAnimationController.Direction

internal data class EpubTurnPage<T>(
    val viewSlot: FieldHolder<T>,
    val target: EpubPageTarget,
    val generation: Long,
    val revision: Long,
    val requestGeneration: Int
) {
    constructor(view: T, target: EpubPageTarget, generation: Long, revision: Long, requestGeneration: Int) :
        this(FieldHolder(view), target, generation, revision, requestGeneration)

    /** 测试只读入口；主流程读 viewSlot.value，避免 WebView getter 来源告警。 */
    val view: T get() = viewSlot.value
}

/** The sheets belong to one turn, even while preloading rotates other view roles. */
internal class EpubTurnContext<T>(
    val serial: Long,
    val direction: Direction,
    val reverseAxis: Boolean,
    val current: EpubTurnPage<T>,
    val target: EpubTurnPage<T>
) {
    val upper get() = if (direction == Direction.PREV) target else current
    val lower get() = if (direction == Direction.PREV) current else target
    private var finished = false

    fun owns(view: T): Boolean = view === current.viewSlot.value || view === target.viewSlot.value

    fun matches(view: T, generation: Long, revision: Long): Boolean {
        val page = when {
            view === current.viewSlot.value -> current
            view === target.viewSlot.value -> target
            else -> return false
        }
        return page.generation == generation && page.revision == revision
    }

    fun finishOnce(): Boolean {
        if (finished) return false
        finished = true
        return true
    }
}
