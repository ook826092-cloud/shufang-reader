package app.shufang.reader.domain.model


internal data class ReceivedNotice(
    val id: String,
    val title: String,
    val message: String,
    val receivedAt: Long,
    val imageUrl: String? = null
)
