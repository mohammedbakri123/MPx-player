package com.mpx.player.ui.screens.local

import androidx.compose.ui.unit.dp
import com.mpx.player.domain.settings.ThumbnailSize
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderThumbnailSizeTest {

    @Test
    fun `folderDividerStart stays fixed at 104dp regardless of thumbnail size setting`() {
        assertEquals(104.dp, folderDividerStart(ThumbnailSize.SMALL))
        assertEquals(104.dp, folderDividerStart(ThumbnailSize.MEDIUM))
        assertEquals(104.dp, folderDividerStart(ThumbnailSize.LARGE))
        assertEquals(104.dp, folderDividerStart())
    }
}
