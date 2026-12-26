package com.damda.feature.social

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.damda.core.model.Product
import com.damda.core.model.ProductStatus
import com.damda.core.ui.format.DamdaFormatters
import java.io.File
import java.io.FileOutputStream

/**
 * Formats a wishlist folder into KakaoTalk/messenger-friendly text
 * or renders an editorial Damda Wishboard PNG card completely on-device.
 */
object WishlistShareFormatter {

    fun buildShareText(folderTitle: String, products: List<Product>): String {
        val active = products.filter { it.status != ProductStatus.DISCONTINUED }
        val total = active.sumOf { DamdaFormatters.effectiveKrwUnitPrice(it) * it.quantity }
        return buildString {
            appendLine("[Damda 위시리스트 · $folderTitle]")
            appendLine("총 ${active.size}개 · 합계 ${DamdaFormatters.formatKrw(total)}")
            appendLine()
            active.forEachIndexed { idx, p ->
                val brandPrefix = p.brand?.let { "$it · " }.orEmpty()
                val optQty = listOfNotNull(
                    p.optionText?.takeIf { it.isNotBlank() },
                    if (p.quantity > 1) "${p.quantity}개" else null,
                ).joinToString(" / ")
                val optSuffix = if (optQty.isNotBlank()) " ($optQty)" else ""
                appendLine("${idx + 1}. [$brandPrefix${p.mallName}] ${p.title}$optSuffix")
                appendLine("   ${DamdaFormatters.formatKrw(DamdaFormatters.effectiveKrwUnitPrice(p) * p.quantity)}")
                appendLine("   ${p.url}")
            }
            appendLine()
            append("Curated with Damda")
        }
    }

    fun generateWishboardPng(
        context: Context,
        folderTitle: String,
        products: List<Product>,
    ): File {
        val items = products.filter { it.status != ProductStatus.DISCONTINUED }.take(8)
        val width = 1080
        val rowHeight = 148
        val headerHeight = 260
        val footerHeight = 150
        val height = (headerHeight + (items.size.coerceAtLeast(1) * rowHeight) + footerHeight).coerceAtLeast(720)

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Background (#F8F9FC)
        canvas.drawColor(Color.parseColor("#F8F9FC"))

        val deepIndigo = Color.parseColor("#152242")
        val accentIndigo = Color.parseColor("#3B5BDB")
        val mutedText = Color.parseColor("#647087")

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentIndigo
            textSize = 32f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = deepIndigo
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 30f
        }
        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        }
        val itemTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = deepIndigo
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val itemPricePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentIndigo
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val totalAmount = items.sumOf { DamdaFormatters.effectiveKrwUnitPrice(it) * it.quantity }
        canvas.drawText("DAMDA WISHBOARD", 64f, 96f, brandPaint)
        canvas.drawText(folderTitle, 64f, 168f, titlePaint)
        canvas.drawText(
            "총 ${items.size}개 아이템 · 합계 ${DamdaFormatters.formatKrw(totalAmount)}",
            64f,
            218f,
            subPaint,
        )

        var y = headerHeight.toFloat()
        items.forEachIndexed { idx, item ->
            val rect = RectF(56f, y, width - 56f, y + rowHeight - 20f)
            canvas.drawRoundRect(rect, 28f, 28f, cardBgPaint)

            val meta = listOfNotNull("${idx + 1}. ${item.mallName}", item.brand).joinToString(" · ")
            canvas.drawText(meta, 92f, y + 48f, subPaint)

            val trimmedTitle = if (item.title.length > 22) item.title.take(22) + "…" else item.title
            canvas.drawText(trimmedTitle, 92f, y + 96f, itemTitlePaint)
            canvas.drawText(DamdaFormatters.formatKrw(DamdaFormatters.effectiveKrwUnitPrice(item) * item.quantity), width - 92f, y + 96f, itemPricePaint)
            y += rowHeight
        }

        // Editorial Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 26f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Damda · Curated Living", width / 2f, height - 60f, footerPaint)

        val dir = File(context.cacheDir, "wishboards").apply { mkdirs() }
        val outFile = File(dir, "damda_wishboard_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        bitmap.recycle()
        return outFile
    }

    fun shareWishboardImage(context: Context, imageFile: File, folderTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "[Damda] $folderTitle 위시리스트")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "위시보드 이미지 공유"))
    }
}
