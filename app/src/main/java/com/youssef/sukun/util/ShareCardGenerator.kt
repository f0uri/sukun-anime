package com.youssef.sukun.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import coil3.request.SuccessResult
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.youssef.sukun.R
import com.youssef.sukun.data.db.AnimeEntity
import com.youssef.sukun.ui.common.displayTitle
import com.youssef.sukun.ui.common.formatFullDate
import com.youssef.sukun.ui.common.statusLabel
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Renders an elegant 1080x1350 share card: the design's red header with
 * the Sukun brand, the cover, the title and the next-episode time. Saved
 * as a PNG in the cache dir and shared as an image (FileProvider).
 */
object ShareCardGenerator {

    private const val CARD_W = 1080
    private const val CARD_H = 1350

    suspend fun generateCard(context: Context, anime: AnimeEntity): File =
        withContext(Dispatchers.IO) {
            val bitmap = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            // Light background
            canvas.drawColor(0xFFF2F2F7.toInt())

            // Red header (#FA2D48, the design's accent)
            val headerPaint = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, CARD_W.toFloat(), 0f,
                    intArrayOf(0xFFFA2D48.toInt(), 0xFFFA2D48.toInt()),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, CARD_W.toFloat(), 300f, headerPaint)

            // Brand
            val brandPaint = Paint().apply {
                color = 0xFFFFFFFF.toInt()
                textSize = 72f
                typeface = boldFont(context)
                textAlign = Paint.Align.CENTER
                isAntiAlias = true
            }
            canvas.drawText("Sukun", CARD_W / 2f, 135f, brandPaint)
            val brandSubPaint = Paint().apply {
                color = 0xE6FFFFFF.toInt()
                textSize = 34f
                typeface = regularFont(context)
                textAlign = Paint.Align.CENTER
                isAntiAlias = true
            }
            canvas.drawText(context.getString(R.string.share_brand_sub), CARD_W / 2f, 205f, brandSubPaint)

            // Cover: 560x840, rounded 40, overlapping the header
            val coverBitmap = loadCover(context, anime.coverImageUrl)
            if (coverBitmap != null) {
                val left = (CARD_W - 560) / 2f
                val top = 230f
                val path = Path().apply {
                    addRoundRect(
                        RectF(left, top, left + 560f, top + 840f),
                        40f, 40f, Path.Direction.CW
                    )
                }
                canvas.save()
                canvas.clipPath(path)
                canvas.drawBitmap(
                    coverBitmap,
                    null,
                    RectF(left, top, left + 560f, top + 840f),
                    null
                )
                canvas.restore()
                coverBitmap.recycle()
            }

            // Title (max 2 lines, centered)
            val titlePaint = TextPaint().apply {
                color = 0xFF000000.toInt()
                textSize = 56f
                typeface = boldFont(context)
                isAntiAlias = true
            }
            val title = displayTitle(anime)
            val titleLayout = StaticLayout.Builder.obtain(
                title, 0, title.length, titlePaint, CARD_W - 160
            )
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.2f)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            canvas.save()
            canvas.translate(80f, 1110f)
            titleLayout.draw(canvas)
            canvas.restore()

            // Next episode / status line
            val nextLine = if (anime.nextAiringEpisode != null && anime.nextAiringAt != null) {
                context.getString(R.string.episode_badge, anime.nextAiringEpisode, formatFullDate(anime.nextAiringAt))
            } else {
                statusLabel(context, anime.status).ifEmpty { displayTitle(anime) }
            }
            val linePaint = Paint().apply {
                color = 0xFFFA2D48.toInt()
                textSize = 38f
                typeface = regularFont(context)
                textAlign = Paint.Align.CENTER
                isAntiAlias = true
            }
            canvas.drawText(nextLine, CARD_W / 2f, 1290f, linePaint)

            val file = File(context.cacheDir, "share").apply { mkdirs() }
                .let { dir -> File(dir, "sukun-card-${anime.id}.png") }
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()
            file
        }

    private suspend fun loadCover(context: Context, url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        return try {
            val request = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request)
            if (result is SuccessResult) result.image?.toBitmap() else null
        } catch (e: Exception) {
            null
        }
    }

    private fun boldFont(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.ibm_plex_sans_arabic_bold)
            ?: Typeface.DEFAULT_BOLD

    private fun regularFont(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.ibm_plex_sans_arabic_regular)
            ?: Typeface.DEFAULT

    fun shareCard(context: Context, file: File) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_card)))
    }
}
