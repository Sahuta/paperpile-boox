package com.example.paperfinder

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject

/**
 * Paper Finder for Boox
 *
 * WebView に検索UI(assets/index.html)を載せる薄いネイティブシェル。
 * ネイティブが担うのは次の3点だけ:
 *  1. Storage Access Framework で Paperpile フォルダを選ばせ、配下の PDF を再帰列挙して
 *     {name, content-uri} のリストとして JS に渡す。
 *  2. BibTeX ファイルを選ばせてテキストとして JS に渡す。
 *  3. JS からの要求で content:// URI を ACTION_VIEW intent で外部ビューア(NeoReader等)に渡す。
 * content:// URI を使うため FileUriExposedException は発生しない。
 */
class MainActivity : Activity() {

    private lateinit var web: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true      // localStorage でBibTeX/索引をキャッシュ
            allowFileAccess = true
            allowContentAccess = true
        }
        web.addJavascriptInterface(Bridge(), "Android")
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
    }

    /** JS から呼ばれるブリッジ */
    inner class Bridge {
        @JavascriptInterface
        fun pickFolder() = runOnUiThread {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            i.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
            startActivityForResult(i, REQ_TREE)
        }

        @JavascriptInterface
        fun pickBib() = runOnUiThread {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
            i.type = "*/*"   // .bib は登録MIMEが無いので絞らない
            startActivityForResult(i, REQ_BIB)
        }

        @JavascriptInterface
        fun rescan() = runOnUiThread {
            val saved = prefs().getString(KEY_TREE, null)
            if (saved != null) enumerateAndSend(Uri.parse(saved))
        }

        /** 保存済みの .bib を裏で再読込して JS に渡す（起動時のギャップ検知用） */
        @JavascriptInterface
        fun reloadBib() {
            val us = prefs().getString(KEY_BIB, null) ?: return
            Thread {
                try {
                    val text = contentResolver.openInputStream(Uri.parse(us))
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: return@Thread
                    val quoted = JSONObject.quote(text)
                    web.post { web.evaluateJavascript("window.onBibText($quoted)", null) }
                } catch (_: Exception) {}
            }.start()
        }

        @JavascriptInterface
        fun openPdf(uri: String) = runOnUiThread {
            try {
                val i = Intent(Intent.ACTION_VIEW)
                i.setDataAndType(Uri.parse(uri), "application/pdf")
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(Intent.createChooser(i, "PDFを開く"))
            } catch (e: Exception) {
                nativeMessage("開けませんでした: " + (e.message ?: ""))
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        val uri = data.data ?: return
        when (requestCode) {
            REQ_TREE -> {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}
                prefs().edit().putString(KEY_TREE, uri.toString()).apply()
                enumerateAndSend(uri)
            }
            REQ_BIB -> {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {}
                prefs().edit().putString(KEY_BIB, uri.toString()).apply()
                try {
                    val text = contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                    val quoted = JSONObject.quote(text)
                    web.post { web.evaluateJavascript("window.onBibText($quoted)", null) }
                } catch (_: Exception) {}
            }
        }
    }

    private fun enumerateAndSend(treeUri: Uri) {
        web.post { web.evaluateJavascript("window.onScanStart && window.onScanStart()", null) }
        Thread {
            val arr = try { listPdfs(treeUri) } catch (_: Exception) { JSONArray() }
            val js = arr.toString()
            web.post { web.evaluateJavascript("window.onPdfIndex($js)", null) }
        }.start()
    }

    private fun reportProgress(n: Int) {
        web.post { web.evaluateJavascript("window.onScanProgress && window.onScanProgress($n)", null) }
    }

    /** ツリー配下の PDF を再帰列挙（DocumentsContract を直接使い高速化） */
    private fun listPdfs(treeUri: Uri): JSONArray {
        val out = JSONArray()
        val stack = ArrayDeque<String>()
        stack.addLast(DocumentsContract.getTreeDocumentId(treeUri))
        val proj = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        var found = 0
        while (stack.isNotEmpty()) {
            val docId = stack.removeLast()
            val childrenUri =
                DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            contentResolver.query(childrenUri, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2)
                    if (DocumentsContract.Document.MIME_TYPE_DIR == mime) {
                        stack.addLast(id)
                    } else if (name.endsWith(".pdf", ignoreCase = true)) {
                        val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                        out.put(JSONObject().put("name", name).put("uri", fileUri.toString()))
                        found++
                        if (found % 100 == 0) reportProgress(found)
                    }
                }
            }
        }
        return out
    }

    private fun nativeMessage(msg: String) {
        web.evaluateJavascript(
            "window.onNativeMessage && window.onNativeMessage(${JSONObject.quote(msg)})", null
        )
    }

    private fun prefs() = getSharedPreferences("pf", MODE_PRIVATE)

    companion object {
        private const val REQ_TREE = 1
        private const val REQ_BIB = 2
        private const val KEY_TREE = "tree"
        private const val KEY_BIB = "bib"
    }
}
