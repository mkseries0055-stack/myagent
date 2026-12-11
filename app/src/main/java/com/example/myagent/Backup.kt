package com.example.myagent

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

// আপনার বাছা ফোল্ডারে সব ডেটা কপি রাখা ও ফেরত আনা
object Backup {
    val FILES = listOf(
        "chats.json", "vault.json", "rules.txt", "tools.txt", "secrets.txt", "private_notes.txt"
    )

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("app", Context.MODE_PRIVATE)

    fun treeUri(ctx: Context): Uri? =
        prefs(ctx).getString("backup_tree", null)?.let { Uri.parse(it) }

    fun setTree(ctx: Context, uri: Uri) {
        prefs(ctx).edit().putString("backup_tree", uri.toString()).apply()
    }

    fun folderLabel(uri: Uri): String {
        return try {
            val id = DocumentsContract.getTreeDocumentId(uri).substringAfter(':', "")
            if (id.isEmpty()) "মূল ফোল্ডার" else id
        } catch (_: Throwable) {
            "বাছা ফোল্ডার"
        }
    }

    private fun childUri(ctx: Context, tree: Uri, name: String): Uri? {
        val treeId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId)
        ctx.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null, null, null
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == name) {
                    return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
                }
            }
        }
        return null
    }

    fun hasBackup(ctx: Context, tree: Uri): Boolean =
        childUri(ctx, tree, "chats.json") != null || childUri(ctx, tree, "vault.json") != null

    private fun write(ctx: Context, tree: Uri, name: String, bytes: ByteArray) {
        val r = ctx.contentResolver
        var u = childUri(ctx, tree, name)
        if (u == null) {
            val parent = DocumentsContract.buildDocumentUriUsingTree(
                tree, DocumentsContract.getTreeDocumentId(tree)
            )
            u = DocumentsContract.createDocument(r, parent, "application/octet-stream", name)
        }
        if (u != null) {
            r.openOutputStream(u, "wt")?.use { it.write(bytes) }
        }
    }

    // কতগুলো ফাইল কপি হলো তার সংখ্যা; ফোল্ডার না থাকলে -1
    fun backupNow(ctx: Context): Int {
        val tree = treeUri(ctx) ?: return -1
        var n = 0
        for (name in FILES) {
            try {
                val f = File(ctx.applicationContext.filesDir, name)
                if (f.exists()) {
                    write(ctx, tree, name, f.readBytes())
                    n++
                }
            } catch (_: Throwable) {
            }
        }
        return n
    }

    fun restore(ctx: Context): Int {
        val tree = treeUri(ctx) ?: return 0
        var n = 0
        for (name in FILES) {
            try {
                val u = childUri(ctx, tree, name)
                if (u != null) {
                    val bytes = ctx.contentResolver.openInputStream(u)?.use { it.readBytes() }
                    if (bytes != null) {
                        File(ctx.applicationContext.filesDir, name).writeBytes(bytes)
                        n++
                    }
                }
            } catch (_: Throwable) {
            }
        }
        return n
    }

    fun runIfConfigured(ctx: Context) {
        if (treeUri(ctx) == null) return
        val app = ctx.applicationContext
        Thread {
            try {
                backupNow(app)
            } catch (_: Throwable) {
            }
        }.start()
    }
}
