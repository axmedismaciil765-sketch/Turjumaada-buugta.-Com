package com.example.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object BookWebGenerator {

    fun safeWebsiteFileName(bookTitle: String): String {
        val base = bookTitle
            .trim()
            .replace(Regex("[^A-Za-z0-9_\\-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "Buug_Somali" }
            .take(64)
        return "${base}_WebApp.html"
    }

    suspend fun writeWebsiteCacheFile(
        context: Context,
        fileName: String,
        htmlContent: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val webDir = File(context.cacheDir, "websites").apply { mkdirs() }
            val cleanName = fileName.replace(Regex("[^A-Za-z0-9._\\-]"), "_")
                .ifBlank { "book_webapp.html" }
            val targetFile = File(webDir, cleanName)
            targetFile.writeText(htmlContent, Charsets.UTF_8)
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                targetFile
            )
        }
    }

    fun generateBookWebsiteHtml(
        book: BookDoc,
        pages: List<BookPageDoc>,
        glossary: List<GlossaryTermDoc>
    ): String {
        val safeTitle = htmlEscape(book.title.ifBlank { "Turjumaan Buug" })
        val downloadFileName = safeWebsiteFileName(book.title)

        val pagesArray = JSONArray().apply {
            pages.forEach { p ->
                put(
                    JSONObject().apply {
                        put("pageNumber", p.pageNumber.toInt())
                        put("chapterTitle", p.chapterTitle)
                        put("originalText", p.originalText)
                        put("translatedSomaliText", p.translatedSomaliText)
                        put("meaningNotes", p.meaningNotes)
                        put("translated", p.translatedSomaliText.isNotBlank())
                    }
                )
            }
        }

        val glossaryArray = JSONArray().apply {
            glossary.forEach { g ->
                put(
                    JSONObject().apply {
                        put("sourceTerm", g.sourceTerm)
                        put("somaliEquivalent", g.somaliEquivalent)
                        put("contextNote", g.contextNote)
                    }
                )
            }
        }

        val bookJson = JSONObject().apply {
            put("id", book.id)
            put("title", book.title.ifBlank { "Buug Soomaali ah" })
            put("author", book.author.ifBlank { "Qoraa Aan La Xusin" })
            put("sourceLanguage", book.sourceLanguage.ifBlank { "English" })
            put("totalPages", book.totalPages.toInt().coerceAtLeast(pages.size.coerceAtLeast(1)))
            put("translationStyle", book.translationStyle)
            put("downloadFileName", downloadFileName)
            put("pages", pagesArray)
            put("glossary", glossaryArray)
        }

        // Escape sequences so embedded JSON can never prematurely close <script> or inject HTML
        val safeJsonPayload = bookJson.toString()
            .replace("&", "\\u0026")
            .replace("<", "\\u003c")
            .replace(">", "\\u003e")
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")

        return """
<!DOCTYPE html>
<html lang="so">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0" />
  <meta name="mobile-web-app-capable" content="yes" />
  <meta name="apple-mobile-web-app-capable" content="yes" />
  <meta name="theme-color" content="#1A2639" />
  <title>$safeTitle — Web App</title>
  <style>
    :root {
      --bg: #FAF7F2;
      --surface: #FFFFFF;
      --surface-alt: #F3EDE2;
      --ink: #1C1B18;
      --muted: #5F5B52;
      --primary: #1A2639;
      --accent: #C05621;
      --gold: #B7791F;
      --border: #E2D9C8;
      --teal: #2C5E57;
      --danger: #B3261E;
      --font-size: 17px;
    }
    body.theme-sepia {
      --bg: #F4ECD8;
      --surface: #FBF6E9;
      --surface-alt: #EAE0C8;
      --ink: #2C2416;
      --muted: #665A45;
      --border: #D9CCA9;
    }
    body.theme-dark {
      --bg: #11141A;
      --surface: #1A1F29;
      --surface-alt: #242B38;
      --ink: #ECE7DD;
      --muted: #A9A296;
      --primary: #8AB4F8;
      --accent: #E88B5A;
      --border: #2F3746;
      --teal: #65B2A6;
    }
    * { box-sizing: border-box; }
    html, body { margin: 0; padding: 0; background: var(--bg); color: var(--ink); }
    body {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      min-height: 100vh;
      display: flex;
      flex-direction: column;
    }
    .app-header {
      position: sticky;
      top: 0;
      z-index: 40;
      background: var(--surface);
      border-bottom: 1px solid var(--border);
      padding: 10px 14px;
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      align-items: center;
      justify-content: space-between;
    }
    .app-brand {
      display: flex;
      align-items: center;
      gap: 10px;
      min-width: 0;
    }
    .brand-badge {
      background: #1A2639;
      color: #F3C289;
      width: 34px;
      height: 34px;
      border-radius: 10px;
      display: grid;
      place-items: center;
      font-weight: 800;
      font-size: 16px;
      flex-shrink: 0;
    }
    .brand-title {
      font-weight: 700;
      font-size: 15px;
      color: var(--primary);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      max-width: 240px;
    }
    .brand-sub { font-size: 11px; color: var(--muted); }
    .header-tools { display: flex; flex-wrap: wrap; gap: 6px; align-items: center; }
    .btn {
      appearance: none;
      border: 1px solid var(--border);
      background: var(--surface-alt);
      color: var(--ink);
      padding: 7px 11px;
      border-radius: 10px;
      font-size: 13px;
      font-weight: 600;
      cursor: pointer;
      display: inline-flex;
      align-items: center;
      gap: 5px;
      min-height: 36px;
    }
    .btn:active { transform: scale(0.98); }
    .btn-primary { background: var(--accent); color: #fff; border-color: var(--accent); }
    .btn-teal { background: var(--teal); color: #fff; border-color: var(--teal); }
    .btn-dark { background: #1A2639; color: #fff; border-color: #1A2639; }
    .app-tabs {
      display: flex;
      gap: 6px;
      padding: 8px 14px;
      background: var(--surface);
      border-bottom: 1px solid var(--border);
      overflow-x: auto;
    }
    .tab-btn {
      border: 1px solid transparent;
      background: transparent;
      color: var(--muted);
      padding: 8px 14px;
      border-radius: 999px;
      font-size: 13px;
      font-weight: 700;
      cursor: pointer;
      white-space: nowrap;
    }
    .tab-btn.active {
      background: var(--primary);
      color: #fff;
    }
    body.theme-dark .tab-btn.active { color: #11141A; }
    .app-shell {
      flex: 1;
      max-width: 1160px;
      width: 100%;
      margin: 0 auto;
      display: grid;
      grid-template-columns: 260px 1fr;
      gap: 18px;
      padding: 16px 14px 48px;
    }
    @media (max-width: 860px) {
      .app-shell { grid-template-columns: 1fr; }
      .sidebar-panel { display: none; }
      .sidebar-panel.mobile-open { display: block; }
    }
    .panel {
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 16px;
      padding: 16px;
    }
    .sidebar-panel {
      align-self: start;
      position: sticky;
      top: 116px;
      max-height: calc(100vh - 134px);
      overflow-y: auto;
    }
    .search-box {
      width: 100%;
      padding: 9px 11px;
      border-radius: 10px;
      border: 1px solid var(--border);
      background: var(--bg);
      color: var(--ink);
      font-size: 13px;
      margin-bottom: 10px;
    }
    .toc-item {
      display: flex;
      justify-content: space-between;
      align-items: center;
      width: 100%;
      text-align: left;
      background: transparent;
      border: none;
      border-left: 3px solid var(--border);
      padding: 7px 9px;
      border-radius: 6px;
      color: var(--ink);
      font-size: 13px;
      cursor: pointer;
      margin-bottom: 3px;
    }
    .toc-item.done { border-left-color: var(--teal); }
    .toc-item.active { background: var(--surface-alt); font-weight: 700; border-left-color: var(--accent); }
    .hero-card {
      background: linear-gradient(135deg, #1A2639 0%, #2C3E57 100%);
      color: #FAF7F2;
      border-radius: 18px;
      padding: 20px;
      margin-bottom: 16px;
    }
    .hero-card h1 {
      margin: 4px 0 6px;
      font-family: Georgia, serif;
      font-size: clamp(20px, 3.6vw, 28px);
    }
    .progress-bar {
      height: 8px;
      border-radius: 999px;
      background: rgba(255,255,255,0.2);
      overflow: hidden;
      margin: 10px 0 6px;
    }
    .progress-fill { height: 100%; background: #E8965A; transition: width 0.25s ease; }
    .pager-bar {
      display: flex;
      flex-wrap: wrap;
      gap: 8px;
      align-items: center;
      justify-content: space-between;
      margin-bottom: 14px;
    }
    .page-grid {
      display: grid;
      grid-template-columns: 1fr;
      gap: 14px;
    }
    .page-grid.split { grid-template-columns: 1fr 1fr; }
    @media (max-width: 720px) { .page-grid.split { grid-template-columns: 1fr; } }
    .prose-view {
      font-family: Georgia, "Times New Roman", serif;
      font-size: var(--font-size);
      line-height: 1.78;
    }
    .prose-view h3 { color: var(--primary); font-size: 1.15em; margin: 14px 0 8px; }
    .prose-view p { margin: 0 0 12px; }
    textarea, input.field {
      width: 100%;
      padding: 10px 12px;
      border-radius: 10px;
      border: 1px solid var(--border);
      background: var(--bg);
      color: var(--ink);
      font-family: inherit;
      font-size: 15px;
      line-height: 1.6;
    }
    textarea { min-height: 190px; resize: vertical; }
    .meaning-box {
      margin-top: 12px;
      background: var(--surface-alt);
      border-left: 4px solid var(--gold);
      border-radius: 8px;
      padding: 11px 13px;
      font-size: 14px;
    }
    .pill {
      display: inline-block;
      font-size: 11px;
      font-weight: 700;
      padding: 3px 9px;
      border-radius: 999px;
      background: var(--surface-alt);
      color: var(--muted);
    }
    .pill.done { background: rgba(44,94,87,0.16); color: var(--teal); }
    .toast {
      position: fixed;
      bottom: 18px;
      left: 50%;
      transform: translateX(-50%);
      background: #1A2639;
      color: #fff;
      padding: 10px 16px;
      border-radius: 999px;
      font-size: 13px;
      font-weight: 600;
      z-index: 60;
      display: none;
      box-shadow: 0 6px 20px rgba(0,0,0,0.24);
    }
    .glossary-grid {
      display: grid;
      grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
      gap: 10px;
      margin-top: 12px;
    }
    .glossary-card {
      background: var(--surface-alt);
      border-radius: 12px;
      padding: 12px;
    }
    .muted { color: var(--muted); font-size: 13px; }
    .row { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
    @media print {
      .app-header, .app-tabs, .sidebar-panel, .pager-bar, .no-print { display: none !important; }
      .app-shell { display: block; padding: 0; }
    }
  </style>
</head>
<body>
  <header class="app-header">
    <div class="app-brand">
      <div class="brand-badge">T</div>
      <div>
        <div id="hdrTitle" class="brand-title">$safeTitle</div>
        <div id="hdrSub" class="brand-sub">Web App • Af-Soomaali Hufan</div>
      </div>
    </div>
    <div class="header-tools">
      <button type="button" class="btn" onclick="changeFont(-1)">A-</button>
      <button type="button" class="btn" onclick="changeFont(1)">A+</button>
      <button type="button" class="btn" onclick="cycleTheme()">Midabka</button>
      <button type="button" class="btn btn-primary" onclick="downloadWebAppHtml()">⬇ Soo Degso (.HTML)</button>
    </div>
  </header>

  <nav class="app-tabs">
    <button type="button" class="tab-btn active" data-tab="reader" onclick="switchTab('reader')">📖 Akhri &amp; Turjun</button>
    <button type="button" class="tab-btn" data-tab="all" onclick="switchTab('all')">📚 Buugga oo Dhan</button>
    <button type="button" class="tab-btn" data-tab="newbook" onclick="switchTab('newbook')">➕ Buug Cusub</button>
    <button type="button" class="tab-btn" data-tab="glossary" onclick="switchTab('glossary')">🗂 Qaamuuska</button>
    <button type="button" class="tab-btn" data-tab="export" onclick="switchTab('export')">⬇ Soo Degso &amp; Daabac</button>
  </nav>

  <div class="app-shell">
    <aside id="sidebarPanel" class="panel sidebar-panel">
      <div style="font-weight:700;margin-bottom:8px;">Tusmada Bogagga</div>
      <input id="tocSearch" class="search-box" type="search" placeholder="Raadi bog ama eray..." oninput="renderSidebar()" />
      <div id="tocList"></div>
    </aside>

    <main id="mainView"></main>
  </div>

  <div id="toast" class="toast"></div>

  <script id="book-data" type="application/json">$safeJsonPayload</script>
  <script>
    (function() {
      var raw = document.getElementById('book-data').textContent;
      var BOOK = JSON.parse(raw);
      var STORAGE_KEY = 'turjumaan_webapp_' + (BOOK.id || 'book');
      var HAS_NATIVE = typeof window.TurjumaanBridge !== 'undefined';

      var ui = {
        tab: 'reader',
        pageNumber: 1,
        theme: 'light',
        fontSize: 17,
        splitView: false,
        editMode: false
      };

      function loadState() {
        try {
          var saved = localStorage.getItem(STORAGE_KEY);
          if (saved) {
            var parsed = JSON.parse(saved);
            if (parsed.ui) Object.assign(ui, parsed.ui);
            if (Array.isArray(parsed.pageEdits) && !HAS_NATIVE) {
              parsed.pageEdits.forEach(function(ed) {
                var p = BOOK.pages.find(function(x) { return x.pageNumber === ed.pageNumber; });
                if (p) {
                  p.translatedSomaliText = ed.translatedSomaliText;
                  p.meaningNotes = ed.meaningNotes;
                  p.translated = !!ed.translatedSomaliText;
                }
              });
            }
            if (Array.isArray(parsed.extraGlossary) && !HAS_NATIVE) {
              parsed.extraGlossary.forEach(function(g) { BOOK.glossary.push(g); });
            }
          }
        } catch (e) {}
        try {
          if (window.name && window.name.indexOf('TURJ:') === 0) {
            var wn = JSON.parse(window.name.slice(5));
            if (wn && wn.bookId === BOOK.id && wn.ui) {
              Object.assign(ui, wn.ui);
            }
          }
        } catch (e2) {}
      }

      function persistUi() {
        try {
          window.name = 'TURJ:' + JSON.stringify({ bookId: BOOK.id, ui: ui });
        } catch (e) {}
        try {
          var existing = {};
          var rawSaved = localStorage.getItem(STORAGE_KEY);
          if (rawSaved) existing = JSON.parse(rawSaved);
          existing.ui = ui;
          localStorage.setItem(STORAGE_KEY, JSON.stringify(existing));
        } catch (e2) {}
      }

      function persistOfflineEdit(pageNumber, somali, notes) {
        try {
          var data = {};
          var rawSaved = localStorage.getItem(STORAGE_KEY);
          if (rawSaved) data = JSON.parse(rawSaved);
          data.ui = ui;
          data.pageEdits = Array.isArray(data.pageEdits) ? data.pageEdits : [];
          data.pageEdits = data.pageEdits.filter(function(x) { return x.pageNumber !== pageNumber; });
          data.pageEdits.push({ pageNumber: pageNumber, translatedSomaliText: somali, meaningNotes: notes });
          localStorage.setItem(STORAGE_KEY, JSON.stringify(data));
        } catch (e) {}
      }

      function showToast(msg) {
        var t = document.getElementById('toast');
        t.textContent = msg;
        t.style.display = 'block';
        setTimeout(function() { t.style.display = 'none'; }, 2800);
      }

      function esc(str) {
        return String(str || '')
          .replace(/&/g, '&amp;')
          .replace(/</g, '&lt;')
          .replace(/>/g, '&gt;')
          .replace(/"/g, '&quot;')
          .replace(/'/g, '&#39;');
      }

      function formatProseHtml(text) {
        var lines = String(text || '').replace(/\r\n/g, '\n').trim().split('\n');
        var out = [];
        var buf = [];
        function flush() {
          if (buf.length) {
            out.push('<p>' + esc(buf.join(' ')) + '</p>');
            buf = [];
          }
        }
        lines.forEach(function(line) {
          var s = line.trim();
          if (!s) { flush(); }
          else if (s.indexOf('## ') === 0 || s.indexOf('# ') === 0) {
            flush();
            out.push('<h3>' + esc(s.replace(/^#+\s*/, '')) + '</h3>');
          } else {
            buf.push(s);
          }
        });
        flush();
        return out.join('');
      }

      function applyThemeAndFont() {
        document.body.classList.remove('theme-sepia', 'theme-dark');
        if (ui.theme === 'sepia') document.body.classList.add('theme-sepia');
        if (ui.theme === 'dark') document.body.classList.add('theme-dark');
        document.documentElement.style.setProperty('--font-size', ui.fontSize + 'px');
      }

      window.changeFont = function(delta) {
        ui.fontSize = Math.max(13, Math.min(26, ui.fontSize + delta));
        applyThemeAndFont();
        persistUi();
      };

      window.cycleTheme = function() {
        var order = ['light', 'sepia', 'dark'];
        ui.theme = order[(order.indexOf(ui.theme) + 1) % order.length];
        applyThemeAndFont();
        persistUi();
      };

      window.switchTab = function(tab) {
        ui.tab = tab;
        document.querySelectorAll('.tab-btn').forEach(function(b) {
          b.classList.toggle('active', b.getAttribute('data-tab') === tab);
        });
        persistUi();
        renderMain();
      };

      window.goPage = function(num) {
        var maxP = BOOK.pages.length || 1;
        ui.pageNumber = Math.max(1, Math.min(maxP, Number(num) || 1));
        ui.editMode = false;
        ui.tab = 'reader';
        document.querySelectorAll('.tab-btn').forEach(function(b) {
          b.classList.toggle('active', b.getAttribute('data-tab') === 'reader');
        });
        persistUi();
        renderSidebar();
        renderMain();
        window.scrollTo({ top: 0, behavior: 'smooth' });
      };

      window.toggleSplit = function() {
        ui.splitView = !ui.splitView;
        persistUi();
        renderMain();
      };

      window.toggleEdit = function() {
        ui.editMode = !ui.editMode;
        renderMain();
      };

      window.saveCurrentPageEdit = function() {
        var som = document.getElementById('editSomali').value;
        var notes = document.getElementById('editNotes').value;
        var p = BOOK.pages.find(function(x) { return x.pageNumber === ui.pageNumber; });
        if (p) {
          p.translatedSomaliText = som;
          p.meaningNotes = notes;
          p.translated = som.trim().length > 0;
        }
        persistOfflineEdit(ui.pageNumber, som, notes);
        if (HAS_NATIVE && window.TurjumaanBridge.savePageEdit) {
          window.TurjumaanBridge.savePageEdit(ui.pageNumber, som, notes);
          showToast('Bogga ' + ui.pageNumber + ' waa lagu kaydiyey Cloud-ka!');
        } else {
          showToast('Bogga ' + ui.pageNumber + ' waa la kaydiyey!');
        }
        ui.editMode = false;
        renderSidebar();
        renderMain();
      };

      window.aiTranslatePage = function(num) {
        if (HAS_NATIVE && window.TurjumaanBridge.translatePage) {
          showToast('Gemini AI wuxuu turjumayaa bogga ' + num + '...');
          window.TurjumaanBridge.translatePage(num);
        } else {
          showToast('Fur app-ka Android si aad u isticmaasho Gemini AI.');
        }
      };

      window.aiPolishPage = function(num) {
        if (HAS_NATIVE && window.TurjumaanBridge.polishPage) {
          showToast('Gemini AI wuxuu qurxinayaa bogga ' + num + '...');
          window.TurjumaanBridge.polishPage(num);
        } else {
          showToast('Fur app-ka Android si aad u isticmaasho Qurxinta AI.');
        }
      };

      window.addGlossaryEntry = function(ev) {
        if (ev) ev.preventDefault();
        var src = document.getElementById('gSrc').value.trim();
        var som = document.getElementById('gSom').value.trim();
        var note = document.getElementById('gNote').value.trim();
        if (!src || !som) {
          showToast('Fadlan geli ereyga asalka ah iyo macnaha Soomaaliga.');
          return;
        }
        var entry = { sourceTerm: src, somaliEquivalent: som, contextNote: note };
        BOOK.glossary.push(entry);
        if (HAS_NATIVE && window.TurjumaanBridge.addGlossaryTerm) {
          window.TurjumaanBridge.addGlossaryTerm(src, som, note);
        } else {
          try {
            var d = JSON.parse(localStorage.getItem(STORAGE_KEY) || '{}');
            d.extraGlossary = Array.isArray(d.extraGlossary) ? d.extraGlossary : [];
            d.extraGlossary.push(entry);
            localStorage.setItem(STORAGE_KEY, JSON.stringify(d));
          } catch (e) {}
        }
        showToast('Ereyga cusub waa la kaydiyey!');
        renderMain();
      };

      window.downloadWebAppHtml = function() {
        if (HAS_NATIVE && window.TurjumaanBridge.downloadHtml) {
          window.TurjumaanBridge.downloadHtml();
          return;
        }
        try {
          var updatedJson = JSON.stringify(BOOK)
            .replace(/&/g, '\\u0026')
            .replace(/</g, '\\u003c')
            .replace(/>/g, '\\u003e');
          var dataEl = document.getElementById('book-data');
          dataEl.textContent = updatedJson;
          var html = '<!DOCTYPE html>\n' + document.documentElement.outerHTML;
          var blob = new Blob([html], { type: 'text/html;charset=utf-8' });
          var url = URL.createObjectURL(blob);
          var a = document.createElement('a');
          a.href = url;
          a.download = BOOK.downloadFileName || 'Turjumaan_WebApp.html';
          document.body.appendChild(a);
          a.click();
          document.body.removeChild(a);
          setTimeout(function() { URL.revokeObjectURL(url); }, 8000);
          showToast('Web App-ka (.HTML) waa la soo dejiyey!');
        } catch (e) {
          showToast('Soo dejintu way xannibantay; isticmaal Daabac / PDF.');
        }
      };

      window.downloadBookTxt = function() {
        if (HAS_NATIVE && window.TurjumaanBridge.downloadTxt) {
          window.TurjumaanBridge.downloadTxt();
          return;
        }
        var lines = [BOOK.title.toUpperCase(), 'Qoraaga: ' + BOOK.author, ''];
        BOOK.pages.forEach(function(p) {
          lines.push('--- BOGGA ' + p.pageNumber + ' ---');
          lines.push(p.translatedSomaliText || p.originalText || '');
          if (p.meaningNotes) lines.push('[Micne]: ' + p.meaningNotes);
          lines.push('');
        });
        var blob = new Blob([lines.join('\n')], { type: 'text/plain;charset=utf-8' });
        var url = URL.createObjectURL(blob);
        var a = document.createElement('a');
        a.href = url;
        a.download = (BOOK.title.replace(/[^A-Za-z0-9_-]/g, '_') || 'Buug') + '_Somali.txt';
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        setTimeout(function() { URL.revokeObjectURL(url); }, 8000);
      };

      window.importTxtFileInWeb = function(input) {
        var file = input && input.files && input.files[0];
        if (!file) return;
        var reader = new FileReader();
        reader.onload = function(e) {
          var titleInput = document.getElementById('nbTitle');
          var bodyInput = document.getElementById('nbBody');
          if (titleInput && !titleInput.value.trim()) {
            titleInput.value = file.name.replace(/\.[^.]+$/, '');
          }
          if (bodyInput) {
            bodyInput.value = String(e.target.result || '');
          }
          showToast('Faylka qoraalka waa la soo geliyey!');
        };
        reader.readAsText(file, 'UTF-8');
      };

      window.createBookInWeb = function(ev) {
        if (ev) ev.preventDefault();
        var title = (document.getElementById('nbTitle').value || '').trim() || 'Buug Cusub';
        var author = (document.getElementById('nbAuthor').value || '').trim() || 'Qoraa Aan La Xusin';
        var targetCount = Math.max(1, Math.min(300, Number(document.getElementById('nbPages').value) || 52));
        var raw = (document.getElementById('nbBody').value || '').replace(/\r\n/g, '\n').trim();
        var newPages = [];
        if (!raw) {
          for (var i = 1; i <= targetCount; i++) {
            newPages.push({ pageNumber: i, chapterTitle: 'Bogga ' + i, originalText: '', translatedSomaliText: '', meaningNotes: '', translated: false });
          }
        } else {
          var chunkSize = Math.max(400, Math.ceil(raw.length / targetCount));
          for (var p = 0; p < raw.length; p += chunkSize) {
            var num = newPages.length + 1;
            newPages.push({ pageNumber: num, chapterTitle: 'Bogga ' + num, originalText: raw.slice(p, p + chunkSize), translatedSomaliText: '', meaningNotes: '', translated: false });
          }
          while (newPages.length < targetCount) {
            var n = newPages.length + 1;
            newPages.push({ pageNumber: n, chapterTitle: 'Bogga ' + n, originalText: '', translatedSomaliText: '', meaningNotes: '', translated: false });
          }
        }
        BOOK.id = 'web_' + Date.now();
        BOOK.title = title;
        BOOK.author = author;
        BOOK.totalPages = newPages.length;
        BOOK.pages = newPages;
        BOOK.glossary = [];
        BOOK.downloadFileName = title.replace(/[^A-Za-z0-9_-]/g, '_') + '_WebApp.html';
        document.getElementById('hdrTitle').textContent = title;
        ui.pageNumber = 1;
        ui.tab = 'reader';
        persistUi();
        try { localStorage.setItem('turjumaan_webapp_' + BOOK.id, JSON.stringify({ ui: ui })); } catch (e) {}
        document.querySelectorAll('.tab-btn').forEach(function(b) {
          b.classList.toggle('active', b.getAttribute('data-tab') === 'reader');
        });
        window.renderSidebar();
        renderMain();
        showToast('Buugga cusub (' + newPages.length + ' bog) waa la abuuray!');
      };

      window.renderSidebar = function() {
        var q = (document.getElementById('tocSearch').value || '').trim().toLowerCase();
        var list = document.getElementById('tocList');
        list.innerHTML = '';
        BOOK.pages.forEach(function(p) {
          var hay = (p.chapterTitle + ' ' + p.translatedSomaliText + ' ' + p.originalText).toLowerCase();
          if (q && hay.indexOf(q) === -1 && String(p.pageNumber).indexOf(q) === -1) return;
          var btn = document.createElement('button');
          btn.type = 'button';
          btn.className = 'toc-item' + (p.translated ? ' done' : '') + (p.pageNumber === ui.pageNumber ? ' active' : '');
          btn.onclick = function() { goPage(p.pageNumber); };
          var titleSpan = document.createElement('span');
          titleSpan.textContent = 'Bogga ' + p.pageNumber;
          var statusSpan = document.createElement('span');
          statusSpan.textContent = p.translated ? '✓' : '•';
          statusSpan.style.color = p.translated ? 'var(--teal)' : 'var(--muted)';
          btn.appendChild(titleSpan);
          btn.appendChild(statusSpan);
          list.appendChild(btn);
        });
      }

      function renderMain() {
        var main = document.getElementById('mainView');
        var total = BOOK.totalPages || BOOK.pages.length || 1;
        var doneCount = BOOK.pages.filter(function(p) { return !!p.translatedSomaliText; }).length;
        var pct = Math.min(100, Math.round((doneCount * 100) / total));
        document.getElementById('hdrSub').textContent = doneCount + ' / ' + total + ' bog la turjumay (' + pct + '%)';

        if (ui.tab === 'reader') {
          var p = BOOK.pages.find(function(x) { return x.pageNumber === ui.pageNumber; }) || BOOK.pages[0];
          if (!p) { main.innerHTML = '<div class="panel">Bogag lama helin.</div>'; return; }
          var html = [];
          html.push('<div class="hero-card">');
          html.push('<div style="font-size:12px;color:#F3C289;font-weight:700;">WEB APPLICATION • BUUGGA ' + total + ' BOG</div>');
          html.push('<h1>' + esc(BOOK.title) + '</h1>');
          html.push('<div style="font-size:13px;color:#D7DCE5;">' + esc(BOOK.author) + ' · ' + doneCount + ' / ' + total + ' bog (' + pct + '%)</div>');
          html.push('<div class="progress-bar"><div class="progress-fill" style="width:' + pct + '%"></div></div>');
          html.push('</div>');

          html.push('<div class="panel">');
          html.push('<div class="pager-bar">');
          html.push('<div class="row">');
          html.push('<button type="button" class="btn" ' + (p.pageNumber <= 1 ? 'disabled' : '') + ' onclick="goPage(' + (p.pageNumber - 1) + ')">← Hore</button>');
          html.push('<strong>Bogga ' + p.pageNumber + ' / ' + total + '</strong>');
          html.push('<button type="button" class="btn" ' + (p.pageNumber >= BOOK.pages.length ? 'disabled' : '') + ' onclick="goPage(' + (p.pageNumber + 1) + ')">Xiga →</button>');
          html.push('</div>');
          html.push('<div class="row">');
          if (HAS_NATIVE) {
            html.push('<button type="button" class="btn btn-dark" onclick="aiTranslatePage(' + p.pageNumber + ')">✨ Turjun AI</button>');
            html.push('<button type="button" class="btn btn-teal" onclick="aiPolishPage(' + p.pageNumber + ')">🪄 Qurxi AI</button>');
          }
          html.push('<button type="button" class="btn" onclick="toggleSplit()">' + (ui.splitView ? 'Hal Bog' : 'Isbarbar Dhig') + '</button>');
          html.push('<button type="button" class="btn btn-primary" onclick="toggleEdit()">' + (ui.editMode ? 'Xir Tafatirka' : '✏️ Tafatir') + '</button>');
          html.push('</div></div>');

          if (p.chapterTitle && p.chapterTitle !== ('Bogga ' + p.pageNumber)) {
            html.push('<div style="margin-bottom:10px;"><span class="pill done">' + esc(p.chapterTitle) + '</span></div>');
          }

          if (ui.editMode) {
            html.push('<div style="display:grid;gap:10px;">');
            html.push('<label style="font-weight:700;font-size:13px;">Turjumaadda Af-Soomaaliga:</label>');
            html.push('<textarea id="editSomali">' + esc(p.translatedSomaliText) + '</textarea>');
            html.push('<label style="font-weight:700;font-size:13px;">Xusuusinta Micnaha &amp; Xikmadda:</label>');
            html.push('<input id="editNotes" class="field" value="' + esc(p.meaningNotes) + '" />');
            html.push('<div class="row"><button type="button" class="btn btn-teal" onclick="saveCurrentPageEdit()">💾 Kaydi Isbeddelka</button></div>');
            html.push('</div>');
          } else {
            html.push('<div class="page-grid' + (ui.splitView ? ' split' : '') + '">');
            if (ui.splitView) {
              html.push('<div class="panel" style="background:var(--bg);"><div class="muted" style="font-weight:700;margin-bottom:8px;">QORAALKA ASALKA (' + esc(BOOK.sourceLanguage) + ')</div><div class="prose-view">' + formatProseHtml(p.originalText) + '</div></div>');
            }
            html.push('<div>');
            if (p.translatedSomaliText) {
              html.push('<div class="prose-view">' + formatProseHtml(p.translatedSomaliText) + '</div>');
            } else {
              html.push('<div class="meaning-box" style="margin-top:0;margin-bottom:12px;">Boggan weli lama turjumin. Riix <strong>Turjun AI</strong> ama <strong>Tafatir</strong> si aad u buuxiso.</div>');
              html.push('<div class="prose-view muted">' + formatProseHtml(p.originalText) + '</div>');
            }
            if (p.meaningNotes) {
              html.push('<div class="meaning-box"><strong>Xusuusinta Micnaha:</strong><div>' + esc(p.meaningNotes) + '</div></div>');
            }
            html.push('</div></div>');
          }
          html.push('</div>');
          main.innerHTML = html.join('');
          return;
        }

        if (ui.tab === 'all') {
          var cards = ['<div class="panel" style="margin-bottom:14px;"><h2 style="margin:0 0 4px;">' + esc(BOOK.title) + ' — Bogagga oo Dhan</h2><div class="muted">Guji bog kasta si aad u tafatirto ama uga shaqeyso.</div></div>'];
          BOOK.pages.forEach(function(p) {
            cards.push('<article class="panel" style="margin-bottom:12px;">');
            cards.push('<div class="pager-bar" style="margin-bottom:8px;"><strong>Bogga ' + p.pageNumber + ' / ' + total + '</strong><button type="button" class="btn" onclick="goPage(' + p.pageNumber + ')">Fur / Tafatir</button></div>');
            cards.push('<div class="prose-view">' + formatProseHtml(p.translatedSomaliText || p.originalText) + '</div>');
            if (p.meaningNotes) cards.push('<div class="meaning-box"><strong>Micne:</strong> ' + esc(p.meaningNotes) + '</div>');
            cards.push('</article>');
          });
          main.innerHTML = cards.join('');
          return;
        }

        if (ui.tab === 'glossary') {
          var gHtml = [];
          gHtml.push('<div class="panel" style="margin-bottom:14px;">');
          gHtml.push('<h2 style="margin:0 0 10px;">Ku Dar Erey Cusub Qaamuuska</h2>');
          gHtml.push('<form onsubmit="addGlossaryEntry(event)" style="display:grid;gap:8px;">');
          gHtml.push('<input id="gSrc" class="field" placeholder="Ereyga asalka ah (tusaale: Wisdom)" />');
          gHtml.push('<input id="gSom" class="field" placeholder="Micnaha Af-Soomaaliga (tusaale: Xikmad & Garasho)" />');
          gHtml.push('<input id="gNote" class="field" placeholder="Faahfaahin kooban (ikhtiyaari)" />');
          gHtml.push('<div><button type="submit" class="btn btn-teal">+ Ku Dar Qaamuuska</button></div>');
          gHtml.push('</form></div>');

          gHtml.push('<div class="panel"><h2 style="margin:0 0 8px;">Qaamuuska Buugga (' + BOOK.glossary.length + ')</h2>');
          if (!BOOK.glossary.length) {
            gHtml.push('<p class="muted">Weli ereyo laguma darin.</p>');
          } else {
            gHtml.push('<div class="glossary-grid">');
            BOOK.glossary.forEach(function(g) {
              gHtml.push('<div class="glossary-card"><div style="font-weight:700;">' + esc(g.sourceTerm) + ' → <span style="color:var(--teal);">' + esc(g.somaliEquivalent) + '</span></div>' + (g.contextNote ? '<div class="muted" style="margin-top:4px;">' + esc(g.contextNote) + '</div>' : '') + '</div>');
            });
            gHtml.push('</div>');
          }
          gHtml.push('</div>');
          main.innerHTML = gHtml.join('');
          return;
        }

        if (ui.tab === 'newbook') {
          main.innerHTML =
            '<div class="panel">' +
            '<h2 style="margin:0 0 6px;">➕ Abuur ama Soo Geli Buug Cusub (Chrome Web App)</h2>' +
            '<p class="muted" style="margin:0 0 12px;">Waxaad halkan ku dari kartaa buug 52 bog ah adigoo soo gelinaya fayl .TXT ah ama ku dhejinaya qoraal, ka dibna bog-bog ayaad uga shaqeyn kartaa Chrome dhexdiisa.</p>' +
            '<form onsubmit="createBookInWeb(event)" style="display:grid;gap:10px;">' +
            '<input id="nbTitle" class="field" placeholder="Magaca buugga (tusaale: Buuggayga 52 Bog)" />' +
            '<input id="nbAuthor" class="field" placeholder="Magaca qoraaga" />' +
            '<input id="nbPages" class="field" type="number" min="1" max="300" value="52" placeholder="Tirada bogagga (52)" />' +
            '<label style="font-size:13px;font-weight:700;">Soo geli fayl qoraal (.TXT):</label>' +
            '<input type="file" accept=".txt,.md,text/plain" onchange="importTxtFileInWeb(this)" />' +
            '<textarea id="nbBody" placeholder="Ama halkan ku dheji qoraalka buugga..."></textarea>' +
            '<div><button type="submit" class="btn btn-primary">Abuur Buugga Web App-ka</button></div>' +
            '</form></div>';
          return;
        }

        if (ui.tab === 'export') {
          main.innerHTML =
            '<div class="panel" style="display:grid;gap:12px;">' +
            '<h2 style="margin:0;">U Isticmaal Sida App ama Soo Degso</h2>' +
            '<p class="muted" style="margin:0;">Web App-kan (.HTML) wuxuu ku shaqeeyaa offline browser kasta (Chrome, Safari, Edge). Waxaad ka tafatiri kartaa boggaga, waxaadna kaydin kartaa qaamuuska adigoo aan internet u baahnayn.</p>' +
            '<div class="row">' +
            '<button type="button" class="btn btn-primary" onclick="downloadWebAppHtml()">⬇ Soo Degso Web App (.HTML)</button>' +
            '<button type="button" class="btn btn-teal" onclick="downloadBookTxt()">📄 Soo Degso Qoraal (.TXT)</button>' +
            '<button type="button" class="btn" onclick="window.print()">🖨 Daabac / PDF</button>' +
            '</div>' +
            (HAS_NATIVE ? '<div class="row"><button type="button" class="btn btn-dark" onclick="window.TurjumaanBridge.openInBrowser()">🌐 Ku Fur Browser-ka</button><button type="button" class="btn" onclick="window.TurjumaanBridge.shareWebsite()">📤 Wadaag Web App</button></div>' : '') +
            '</div>';
        }
      }

      loadState();
      applyThemeAndFont();
      window.renderSidebar();
      renderMain();
    })();
  </script>
</body>
</html>
        """.trimIndent()
    }

    private fun htmlEscape(value: String): String {
        val out = StringBuilder(value.length)
        for (ch in value) {
            when (ch) {
                '&' -> out.append("&amp;")
                '<' -> out.append("&lt;")
                '>' -> out.append("&gt;")
                '"' -> out.append("&quot;")
                '\'' -> out.append("&#39;")
                else -> out.append(ch)
            }
        }
        return out.toString()
    }
}
