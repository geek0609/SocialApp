package net.nosial.socialapp

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import net.nosial.socialapp.platform.PlatformEnv
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class AndroidImageTest {
    private fun jpeg(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
    }

    @Test
    fun largePhotosAreScaledDownBeforeDecoding() {
        // Decoded in full, this would need 192 MB, more than Android draws
        val image = PlatformEnv.decodeImage(jpeg(8000, 6000))
        assertNotNull(image)
        assertEquals(2000 to 1500, image!!.width to image.height)

        val small = PlatformEnv.decodeImage(jpeg(800, 600))
        assertEquals(800 to 600, small!!.width to small.height)
        assertNull(PlatformEnv.decodeImage(byteArrayOf(1, 2, 3)))
    }
}
