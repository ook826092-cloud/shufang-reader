package app.shufang.reader.domain.model

/** Persisted values: 1 列表, 2 标准网格, 3 紧凑网格；旧 CoverFlow/Spine/Tiles(4/5/6) 回落为 Grid。 */
internal object BookshelfLayout {
    const val List = 1
    const val Grid = 2
    const val CompactGrid = 3

    fun normalize(value: Int): Int = if (value in List..CompactGrid) value else Grid

    fun conventional(value: Int): Int = normalize(value)
}
