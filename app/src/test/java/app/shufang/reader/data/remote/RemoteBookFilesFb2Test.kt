package app.shufang.reader.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteBookFilesFb2Test {
    @Test
    fun fb2IsRegisteredForRemoteLibraryMimeAndExtensionFiltering() {
        assertEquals("fb2", RemoteBookFiles.extensionForMimeType("application/x-fictionbook+xml"))
        assertEquals("fb2", RemoteBookFiles.extensionFromName("Book.FB2"))
        assertEquals("application/x-fictionbook+xml", RemoteBookFiles.mimeTypeForExtension("fb2"))
        assertTrue("fb2" in RemoteBookFiles.SUPPORTED_EXTENSIONS)
    }
}
