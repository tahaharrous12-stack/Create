package com.create.data.files.saf

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import com.create.core.common.result.getOrThrow

data class SafEntry(
    val name: String,
    val documentUri: Uri,
    val isDirectory: Boolean,
    val sizeBytes: Long,
)

/**
 * Recorrido SAF con permisos persistibles. Los listados usan DocumentsContract
 * (recorrido paginado del proveedor); lectura/escritura vía ContentResolver.
 * Solo SAF: nunca MANAGE_EXTERNAL_STORAGE (regla del proyecto).
 */
object SafTree {

    fun takePersistablePermission(context: Context, treeUri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
    }

    fun documentFor(context: Context, treeUri: Uri, path: String): AppResult<Uri> = runAppResult {
        require(!path.contains("..")) { "Ruta no permitida: $path" }
        val segments = path.trim('/').split('/').filter { it.isNotBlank() }
        var current = DocumentsContract.buildDocumentUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        for (segment in segments) {
            val child = listChildren(context, treeUri, current).getOrThrow()
                .firstOrNull { it.name == segment }
                ?: error("No existe: $segment en $path")
            current = child.documentUri
        }
        current
    }

    /** Lista los hijos del documento dado (el árbol se usa para resolve). */
    fun listChildren(context: Context, treeUri: Uri, documentUri: Uri): AppResult<List<SafEntry>> = runAppResult {
        val resolver = context.contentResolver
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri,
            DocumentsContract.getDocumentId(documentUri),
        )
        val entries = mutableListOf<SafEntry>()
        resolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0) ?: continue
                val documentId = cursor.getString(1) ?: continue
                val mime = cursor.getString(2) ?: ""
                val size = if (cursor.isNull(3)) 0L else cursor.getLong(3)
                entries += SafEntry(
                    name = name,
                    documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId),
                    isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                    sizeBytes = size,
                )
            }
        }
        entries.sortedWith(compareByDescending<SafEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun readText(context: Context, documentUri: Uri): AppResult<String> = runAppResult {
        context.contentResolver.openInputStream(documentUri)?.use { input ->
            input.readBytes().toString(Charsets.UTF_8)
        } ?: error("No se pudo abrir: $documentUri")
    }

    fun writeText(context: Context, documentUri: Uri, content: String): AppResult<Unit> = runAppResult {
        // Nota: los streams de SAF no exponen fd (no hay fsync directo);
        // el cierre con use{} hace flush del buffer.
        context.contentResolver.openOutputStream(documentUri, "wt")?.use { output ->
            output.write(content.toByteArray(Charsets.UTF_8))
        } ?: error("No se pudo abrir para escritura: $documentUri")
    }

    fun createFile(context: Context, treeUri: Uri, parentDocumentUri: Uri, name: String): AppResult<Uri> = runAppResult {
        DocumentsContract.createDocument(context.contentResolver, parentDocumentUri, "application/octet-stream", name)
            ?: error("No se pudo crear el archivo: $name")
    }

    fun createDirectory(context: Context, parentDocumentUri: Uri, name: String): AppResult<Uri> = runAppResult {
        DocumentsContract.createDocument(
            context.contentResolver,
            parentDocumentUri,
            DocumentsContract.Document.MIME_TYPE_DIR,
            name,
        ) ?: error("No se pudo crear la carpeta: $name")
    }

    fun delete(context: Context, documentUri: Uri): AppResult<Unit> = runAppResult {
        if (!DocumentsContract.deleteDocument(context.contentResolver, documentUri)) {
            error("No se pudo eliminar: $documentUri")
        }
    }
}
