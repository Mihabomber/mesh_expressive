package ru.mesh.expressive.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import ru.mesh.expressive.ui.theme.loadTypeface
import java.io.ByteArrayOutputStream
import java.io.File

/** Копии выбранных пользователем файлов во внутренней памяти приложения. */
object UserFiles {
    private const val MAX_FONT_BYTES = 20 * 1024 * 1024
    private const val AVATAR_SIDE = 512

    data class ImportedFont(val path: String, val name: String)

    /** TTF, OTF или TTC по первым байтам файла. */
    fun looksLikeFont(header: ByteArray): Boolean {
        if (header.size < 4) return false
        val tag = String(header, 0, 4, Charsets.ISO_8859_1)
        return tag == "OTTO" || tag == "true" || tag == "ttcf" || tag == "\u0000\u0001\u0000\u0000"
    }

    private fun readLimited(context: Context, uri: Uri, limit: Int): ByteArray? =
        context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (output.size() + read > limit) return null
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        }

    /** null, если выбранный файл не удалось прочитать как шрифт. Прежний шрифт тогда не трогаем. */
    fun importFont(context: Context, uri: Uri): ImportedFont? = runCatching {
        val bytes = readLimited(context, uri, MAX_FONT_BYTES) ?: return null
        if (!looksLikeFont(bytes)) return null
        val directory = File(context.filesDir, "fonts").apply { mkdirs() }
        // Новое имя на каждую загрузку, чтобы интерфейс заметил замену шрифта
        val target = File(directory, "font_${System.currentTimeMillis()}")
        target.writeBytes(bytes)
        if (loadTypeface(target) == null) {
            target.delete()
            return null
        }
        directory.listFiles()?.filter { it != target }?.forEach { it.delete() }
        val name = context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        ImportedFont(target.absolutePath, name ?: "Свой шрифт")
    }.getOrNull()

    /** Уменьшает фото, поворачивает по EXIF и возвращает file:// адрес копии. */
    fun importAvatar(context: Context, uri: Uri, owner: String): String? = runCatching {
        val bytes = readLimited(context, uri, 40 * 1024 * 1024) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= AVATAR_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null
        val orientation = runCatching {
            ExifInterface(bytes.inputStream())
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val image = if (degrees == 0f) decoded else Bitmap.createBitmap(
            decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(degrees) }, true
        )
        deleteAvatar(context, owner)
        val target = File(context.filesDir, "avatar_${owner}_${System.currentTimeMillis()}.jpg")
        target.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        Uri.fromFile(target).toString()
    }.getOrNull()

    fun deleteAvatar(context: Context, owner: String) {
        context.filesDir.listFiles()
            ?.filter { it.name.startsWith("avatar_${owner}_") }
            ?.forEach { it.delete() }
    }
}
