package ru.nekrasav.deposits.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Запись текстовых файлов выгрузки: сохранение в выбранное место и отправка через «Поделиться». */
class FileExporter(private val context: Context) {
    /**
     * Сохраняет [text] по адресу [uri] в UTF-8; выбрасывает [IOException], если файл недоступен.
     *
     * @param withBom записать метку порядка байтов (нужна только для CSV)
     */
    suspend fun writeTo(uri: Uri, text: String, withBom: Boolean = false) = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Не удалось открыть файл для записи")
        stream.use {
            if (withBom) it.write(BOM)
            it.write(text.toByteArray(Charsets.UTF_8))
        }
    }

    /** Читает файл как текст в UTF-8; метка порядка байтов, если есть, пропускается. */
    suspend fun readText(uri: Uri): String = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("Не удалось открыть файл для чтения")
        val offset = if (bytes.size >= BOM.size && bytes.copyOfRange(0, BOM.size).contentEquals(BOM)) BOM.size else 0
        String(bytes, offset, bytes.size - offset, Charsets.UTF_8)
    }

    /**
     * Готовит отправку выгрузки через стандартное меню «Поделиться»: файл [fileName]
     * с [text] записывается в кэш приложения и передаётся намерением ACTION_SEND
     * через [FileProvider]. Возвращает готовый chooser для [Context.startActivity].
     */
    suspend fun shareIntent(text: String, fileName: String, mimeType: String, withBom: Boolean = false): Intent =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, SHARED_DIR).apply { mkdirs() }
            // Сначала во временный файл: чтобы обрыв не оставил получателю недописанную выгрузку.
            val file = File(dir, fileName)
            val temp = File(dir, "$fileName.part")
            temp.outputStream().use {
                if (withBom) it.write(BOM)
                it.write(text.toByteArray(Charsets.UTF_8))
            }
            if (!temp.renameTo(file)) throw IOException("Не удалось подготовить файл для отправки")

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(send, null)
        }

    companion object {
        private val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        private const val SHARED_DIR = "shared"
    }
}
