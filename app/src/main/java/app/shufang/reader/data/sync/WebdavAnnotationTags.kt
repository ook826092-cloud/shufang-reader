package app.shufang.reader.data.sync

import app.shufang.reader.domain.model.AnnotationTags

internal fun resolveSyncedAnnotationTags(
    hasRemoteTags: Boolean,
    remoteTagsJson: String?,
    localTags: List<String>
): List<String> = if (hasRemoteTags) {
    AnnotationTags.decode(remoteTagsJson)
} else {
    localTags
}
