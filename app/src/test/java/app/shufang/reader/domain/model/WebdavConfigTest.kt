package app.shufang.reader.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class WebdavConfigTest {
    @Test
    fun newDefaultDirectoryMatchesShufangHintWhileLegacyStoredPathIsPreserved() {
        assertEquals("Shufang", WebdavConfig().syncPath)
        assertEquals("Shufang", WebdavConfig(syncPath = "  /  ").normalized().syncPath)
        assertEquals("LumiBooks", WebdavConfig(syncPath = "LumiBooks").normalized().syncPath)
        assertEquals("MyBooks", WebdavConfig(syncPath = " MyBooks/ ").normalized().syncPath)
    }
}
