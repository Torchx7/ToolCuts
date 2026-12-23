package com.example.core

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

data class ReceivedFileEntry(
    val file: File,
    val name: String,
    val sizeBytes: Long,
    val receivedAt: Long = System.currentTimeMillis()
)

data class HttpServerStatus(
    val isRunning: Boolean = false,
    val port: Int = 0,
    val baseUrl: String = "",
    val activeConnections: Int = 0,
    val lastEvent: String = ""
) {
    val tvReceiverUrl: String get() = if (baseUrl.isNotBlank()) "$baseUrl/tv" else ""
    val screenMjpegUrl: String get() = if (baseUrl.isNotBlank()) "$baseUrl/screen.mjpg" else ""
}

sealed interface TvCastPayload {
    data object Standby : TvCastPayload
    data object ScreenMirror : TvCastPayload
    data class Media(val url: String, val title: String, val mimeType: String) : TvCastPayload
    data class ExternalUrl(val url: String, val title: String) : TvCastPayload
    data class BoardText(val title: String, val body: String) : TvCastPayload
}

class WifiHttpServer(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    @Volatile
    private var hostedFiles: List<SharedFileItem> = emptyList()

    @Volatile
    private var latestScreenJpeg: ByteArray? = null

    @Volatile
    private var screenFrameSeq: Long = 0L

    @Volatile
    private var tvStateVersion: Long = 1L

    private val _tvCastPayload = MutableStateFlow<TvCastPayload>(TvCastPayload.Standby)
    val tvCastPayload: StateFlow<TvCastPayload> = _tvCastPayload.asStateFlow()

    private val _status = MutableStateFlow(HttpServerStatus())
    val status: StateFlow<HttpServerStatus> = _status.asStateFlow()

    private val _receivedFiles = MutableStateFlow<List<ReceivedFileEntry>>(emptyList())
    val receivedFiles: StateFlow<List<ReceivedFileEntry>> = _receivedFiles.asStateFlow()

    var onFileTransferEvent: ((name: String, sizeBytes: Long, direction: String) -> Unit)? = null

    init {
        refreshReceivedFiles()
    }

    fun updateFiles(files: List<SharedFileItem>) {
        hostedFiles = files
    }

    fun setTvCastMode(payload: TvCastPayload) {
        _tvCastPayload.value = payload
        tvStateVersion += 1L
    }

    fun updateLiveScreenFrame(jpegBytes: ByteArray) {
        latestScreenJpeg = jpegBytes
        screenFrameSeq += 1L
    }

    fun clearLiveScreenFrame() {
        latestScreenJpeg = null
    }

    fun refreshReceivedFiles() {
        val dir = File(context.filesDir, "received").apply { mkdirs() }
        val list = dir.listFiles()
            ?.filter { it.isFile }
            ?.sortedByDescending { it.lastModified() }
            ?.map {
                ReceivedFileEntry(
                    file = it,
                    name = it.name,
                    sizeBytes = it.length(),
                    receivedAt = it.lastModified()
                )
            }
            .orEmpty()
        _receivedFiles.value = list
    }

    fun start(preferredPort: Int = 8787): Int {
        if (_status.value.isRunning && serverSocket != null) {
            return _status.value.port
        }
        stop()

        val socket = runCatching {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(preferredPort))
            }
        }.getOrElse {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(0))
            }
        }
        serverSocket = socket
        val actualPort = socket.localPort
        val ip = NetworkUtils.getLocalIpv4Address()
        _status.value = HttpServerStatus(
            isRunning = true,
            port = actualPort,
            baseUrl = "http://$ip:$actualPort",
            lastEvent = "Server listening on $ip:$actualPort"
        )

        acceptJob = scope.launch {
            while (isActive && !socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                launch { handleClient(client) }
            }
        }
        return actualPort
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        clearLiveScreenFrame()
        _tvCastPayload.value = TvCastPayload.Standby
        _status.value = HttpServerStatus(isRunning = false)
    }

    fun mediaUrlForIndex(index: Int): String? {
        val st = _status.value
        if (!st.isRunning || index !in hostedFiles.indices) return null
        val encoded = java.net.URLEncoder.encode(hostedFiles[index].name, "UTF-8").replace("+", "%20")
        return "${st.baseUrl}/file/$index/$encoded"
    }

    private fun handleClient(client: Socket) {
        _status.update { it.copy(activeConnections = it.activeConnections + 1) }
        try {
            client.soTimeout = 30_000
            val input = BufferedInputStream(client.getInputStream(), 64 * 1024)
            val output = client.getOutputStream()

            val requestLine = readAsciiLine(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val rawPath = parts[1].substringBefore("?")

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readAsciiLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] =
                        line.substring(colon + 1).trim()
                }
            }

            when {
                method == "GET" && (rawPath == "/" || rawPath == "/index.html") -> {
                    servePortalPage(output)
                }

                method == "GET" && rawPath == "/tv" -> {
                    serveTvReceiverPage(output)
                }

                method == "GET" && rawPath == "/tv/state" -> {
                    serveTvStateJson(output)
                }

                method == "GET" && rawPath == "/screen.mjpg" -> {
                    serveMjpegStream(output)
                }

                method == "GET" && rawPath == "/screen/frame.jpg" -> {
                    serveLatestScreenFrame(output)
                }

                method == "GET" && rawPath.startsWith("/file/") -> {
                    val idxStr = rawPath.removePrefix("/file/").substringBefore("/")
                    val index = idxStr.toIntOrNull()
                    if (index != null && index in hostedFiles.indices) {
                        serveFile(output, hostedFiles[index], headers["range"])
                    } else {
                        sendSimpleResponse(output, 404, "Not Found", "File not found")
                    }
                }

                method == "HEAD" && rawPath.startsWith("/file/") -> {
                    val idxStr = rawPath.removePrefix("/file/").substringBefore("/")
                    val index = idxStr.toIntOrNull()
                    if (index != null && index in hostedFiles.indices) {
                        serveFileHeadersOnly(output, hostedFiles[index])
                    } else {
                        sendSimpleResponse(output, 404, "Not Found", "")
                    }
                }

                method == "POST" && rawPath == "/upload" -> {
                    handleUpload(input, output, headers)
                }

                else -> {
                    sendSimpleResponse(output, 404, "Not Found", "Unknown route")
                }
            }
            output.flush()
        } catch (_: Exception) {
            // Client disconnected or socket closed
        } finally {
            runCatching { client.close() }
            _status.update { it.copy(activeConnections = (it.activeConnections - 1).coerceAtLeast(0)) }
        }
    }

    private fun serveTvStateJson(output: OutputStream) {
        val json = JSONObject()
        json.put("version", tvStateVersion)
        when (val payload = _tvCastPayload.value) {
            is TvCastPayload.Standby -> {
                json.put("mode", "standby")
            }
            is TvCastPayload.ScreenMirror -> {
                json.put("mode", "screen")
                json.put("url", "/screen.mjpg")
            }
            is TvCastPayload.Media -> {
                json.put("mode", "media")
                json.put("url", payload.url)
                json.put("title", payload.title)
                json.put("mime", payload.mimeType)
            }
            is TvCastPayload.ExternalUrl -> {
                json.put("mode", "url")
                json.put("url", payload.url)
                json.put("title", payload.title)
            }
            is TvCastPayload.BoardText -> {
                json.put("mode", "text")
                json.put("title", payload.title)
                json.put("body", payload.body)
            }
        }
        val bytes = json.toString().toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Cache-Control: no-store\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.write(bytes)
    }

    private fun serveLatestScreenFrame(output: OutputStream) {
        val frame = latestScreenJpeg
        if (frame == null) {
            sendSimpleResponse(output, 503, "Service Unavailable", "Screen mirror not active")
            return
        }
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: image/jpeg\r\n")
            append("Cache-Control: no-store, no-cache\r\n")
            append("Content-Length: ${frame.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.write(frame)
    }

    private fun serveMjpegStream(output: OutputStream) {
        val boundary = "toolcutsframe"
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: multipart/x-mixed-replace; boundary=$boundary\r\n")
            append("Cache-Control: no-store, no-cache\r\n")
            append("Pragma: no-cache\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.flush()

        var lastSentSeq = -1L
        while (_status.value.isRunning && _tvCastPayload.value is TvCastPayload.ScreenMirror) {
            val frame = latestScreenJpeg
            val seq = screenFrameSeq
            if (frame != null && seq != lastSentSeq) {
                lastSentSeq = seq
                val partHeader = (
                    "--$boundary\r\n" +
                        "Content-Type: image/jpeg\r\n" +
                        "Content-Length: ${frame.size}\r\n\r\n"
                    ).toByteArray(StandardCharsets.US_ASCII)
                output.write(partHeader)
                output.write(frame)
                output.write("\r\n".toByteArray(StandardCharsets.US_ASCII))
                output.flush()
            } else {
                Thread.sleep(35L)
            }
        }
    }

    private fun serveTvReceiverPage(output: OutputStream) {
        val html = """
            <!doctype html>
            <html>
            <head>
              <meta charset='utf-8'>
              <meta name='viewport' content='width=device-width,initial-scale=1'>
              <title>ToolCuts Raft &bull; Universal TV Receiver</title>
              <style>
                *{box-sizing:border-box}
                html,body{margin:0;width:100%;height:100%;background:#0a0a0c;color:#f4f4f6;font-family:-apple-system,BlinkMacSystemFont,Segoe UI,Roboto,sans-serif;overflow:hidden}
                #stage{width:100%;height:100%;display:flex;align-items:center;justify-content:center;flex-direction:column;padding:24px;text-align:center}
                .badge{background:#e11d48;color:#fff;font-weight:800;padding:8px 14px;border-radius:10px;letter-spacing:1px;margin-bottom:14px}
                video,img{max-width:100%;max-height:100%;object-fit:contain;border-radius:12px}
                iframe{width:100%;height:100%;border:none;background:#fff;border-radius:12px}
                .card{background:#141418;border:1px solid #2e2e38;border-radius:20px;padding:32px;max-width:760px}
                .btn{display:inline-block;margin-top:16px;background:#e11d48;color:#fff;padding:12px 22px;border-radius:10px;text-decoration:none;font-weight:700}
                #hud{position:fixed;top:14px;right:14px;background:rgba(20,20,24,0.78);border:1px solid #e11d48;color:#fff;padding:6px 12px;border-radius:99px;font-size:12px}
              </style>
            </head>
            <body>
              <div id='hud'>ToolCuts Cast &bull; Connected</div>
              <div id='stage'>
                <div class='badge'>TC</div>
                <h1>Universal Cast Receiver Ready</h1>
                <p style='color:#a1a1aa'>Start Screen Mirror, Media Cast, or URL Cast from ToolCuts Raft on your phone.</p>
              </div>
              <script>
                let lastVersion = -1;
                let framePollTimer = null;
                function clearTimers(){
                  if(framePollTimer){ clearInterval(framePollTimer); framePollTimer = null; }
                }
                function safeHttpUrl(raw){
                  if(!raw) return '';
                  if(raw.startsWith('/')) return raw;
                  try{
                    const u = new URL(raw, window.location.href);
                    if(u.protocol === 'http:' || u.protocol === 'https:') return u.href;
                  }catch(e){}
                  return '';
                }
                function render(st){
                  const stage = document.getElementById('stage');
                  const hud = document.getElementById('hud');
                  clearTimers();
                  stage.textContent = '';
                  if(st.mode === 'screen'){
                    hud.textContent = 'Live Screen Mirror';
                    const img = document.createElement('img');
                    img.src = '/screen.mjpg?t=' + Date.now();
                    img.style.width = '100%';
                    img.style.height = '100%';
                    img.onerror = function(){
                      clearTimers();
                      framePollTimer = setInterval(function(){
                        img.src = '/screen/frame.jpg?t=' + Date.now();
                      }, 120);
                    };
                    stage.appendChild(img);
                  } else if(st.mode === 'media'){
                    hud.textContent = st.title || 'Casting Media';
                    const m = (st.mime || '').toLowerCase();
                    const u = safeHttpUrl(st.url);
                    if(m.startsWith('video/')){
                      const v = document.createElement('video');
                      v.src = u; v.controls = true; v.autoplay = true; v.playsInline = true;
                      v.style.width = '100%'; v.style.height = '100%';
                      stage.appendChild(v);
                    } else if(m.startsWith('audio/')){
                      const card = document.createElement('div'); card.className = 'card';
                      const b = document.createElement('div'); b.className = 'badge'; b.textContent = 'AUDIO';
                      const h = document.createElement('h2'); h.textContent = st.title || 'Audio';
                      const a = document.createElement('audio'); a.src = u; a.controls = true; a.autoplay = true; a.style.width = '100%'; a.style.marginTop = '16px';
                      card.append(b, h, a); stage.appendChild(card);
                    } else if(m.startsWith('image/')){
                      const img = document.createElement('img');
                      img.src = u;
                      stage.appendChild(img);
                    } else {
                      const card = document.createElement('div'); card.className = 'card';
                      const h = document.createElement('h2'); h.textContent = st.title || 'Shared File';
                      const a = document.createElement('a'); a.className = 'btn'; a.href = u; a.target = '_blank'; a.rel = 'noopener'; a.textContent = 'Open / Download';
                      card.append(h, a); stage.appendChild(card);
                    }
                  } else if(st.mode === 'url'){
                    hud.textContent = st.title || 'Web Stream Cast';
                    const u = safeHttpUrl(st.url);
                    if(!u){
                      const p = document.createElement('p'); p.textContent = 'Unsupported URL protocol.'; stage.appendChild(p);
                    } else if(/\.(mp4|webm|m3u8|ogg)(\?|$)/i.test(u)){
                      const v = document.createElement('video'); v.src = u; v.controls = true; v.autoplay = true; v.playsInline = true; v.style.width = '100%'; v.style.height = '100%';
                      stage.appendChild(v);
                    } else if(/\.(mp3|wav|aac|flac)(\?|$)/i.test(u)){
                      const card = document.createElement('div'); card.className = 'card';
                      const b = document.createElement('div'); b.className = 'badge'; b.textContent = 'STREAM';
                      const h = document.createElement('h2'); h.textContent = st.title || u;
                      const a = document.createElement('audio'); a.src = u; a.controls = true; a.autoplay = true; a.style.width = '100%';
                      card.append(b, h, a); stage.appendChild(card);
                    } else if(/\.(jpg|jpeg|png|gif|webp)(\?|$)/i.test(u)){
                      const img = document.createElement('img'); img.src = u; stage.appendChild(img);
                    } else {
                      const wrap = document.createElement('div'); wrap.style.cssText = 'width:100%;height:100%;display:flex;flex-direction:column;gap:10px';
                      const f = document.createElement('iframe'); f.src = u;
                      const a = document.createElement('a'); a.className = 'btn'; a.href = u; a.target = '_blank'; a.rel = 'noopener'; a.textContent = 'Open Externally if Site Blocks Embed';
                      wrap.append(f, a); stage.appendChild(wrap);
                    }
                  } else if(st.mode === 'text'){
                    hud.textContent = 'Cast Board';
                    const card = document.createElement('div'); card.className = 'card';
                    const b = document.createElement('div'); b.className = 'badge'; b.textContent = 'TC';
                    const h = document.createElement('h1'); h.textContent = st.title || '';
                    const p = document.createElement('p'); p.style.cssText = 'font-size:24px;line-height:1.45;white-space:pre-wrap'; p.textContent = st.body || '';
                    card.append(b, h, p); stage.appendChild(card);
                  } else {
                    hud.textContent = 'ToolCuts Cast • Standby';
                    const b = document.createElement('div'); b.className = 'badge'; b.textContent = 'TC';
                    const h = document.createElement('h1'); h.textContent = 'Universal Cast Receiver Ready';
                    const p = document.createElement('p'); p.style.color = '#a1a1aa'; p.textContent = 'Choose Screen Mirror, Media, Web URL, or Text on your phone.';
                    stage.append(b, h, p);
                  }
                }
                async function poll(){
                  try{
                    const r = await fetch('/tv/state?t=' + Date.now());
                    if(!r.ok) return;
                    const st = await r.json();
                    if(st.version !== lastVersion){
                      lastVersion = st.version;
                      render(st);
                    }
                  }catch(e){}
                }
                poll();
                setInterval(poll, 850);
              </script>
            </body>
            </html>
        """.trimIndent()

        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.write(bytes)
    }

    private fun servePortalPage(output: OutputStream) {
        val files = hostedFiles
        val rows = if (files.isEmpty()) {
            "<p style='color:#a1a1aa'>No files queued on device yet. You can still upload files to the phone below.</p>"
        } else {
            files.mapIndexed { idx, item ->
                val safeName = escapeHtml(item.name)
                val sizeLabel = formatBytes(item.sizeBytes)
                """
                <div class='card'>
                  <div>
                    <div class='fname'>$safeName</div>
                    <div class='meta'>$sizeLabel &bull; ${escapeHtml(item.mimeType)}</div>
                  </div>
                  <a class='btn' href='/file/$idx/${java.net.URLEncoder.encode(item.name, "UTF-8").replace("+", "%20")}' download='$safeName'>Download</a>
                </div>
                """.trimIndent()
            }.joinToString("\n")
        }

        val html = """
            <!doctype html>
            <html>
            <head>
              <meta charset='utf-8'>
              <meta name='viewport' content='width=device-width,initial-scale=1'>
              <title>ToolCuts Raft &bull; Wi-Fi Drop</title>
              <style>
                body{margin:0;background:#0a0a0c;color:#f4f4f6;font-family:-apple-system,BlinkMacSystemFont,Segoe UI,Roboto,sans-serif;padding:24px;}
                .wrap{max-width:680px;margin:0 auto;}
                .hdr{display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:20px;}
                .badge{background:#e11d48;color:#fff;font-weight:700;padding:6px 10px;border-radius:8px;font-size:13px;}
                h1{font-size:22px;margin:0;}
                .section{background:#141418;border:1px solid #2b2b36;border-radius:16px;padding:18px;margin-bottom:18px;}
                .card{display:flex;justify-content:space-between;align-items:center;gap:12px;background:#1c1c22;border:1px solid #2e2e38;border-radius:12px;padding:12px 14px;margin-top:10px;}
                .fname{font-weight:600;word-break:break-all;}
                .meta{color:#a1a1aa;font-size:12px;margin-top:3px;}
                .btn{background:#e11d48;color:#fff;text-decoration:none;font-weight:600;padding:9px 14px;border-radius:10px;border:none;cursor:pointer;white-space:nowrap;}
                input[type=file]{color:#f4f4f6;margin:10px 0;width:100%;}
              </style>
            </head>
            <body>
              <div class='wrap'>
                <div class='hdr'>
                  <div style='display:flex;align-items:center;gap:12px'><span class='badge'>TC</span><h1>ToolCuts Raft Portal</h1></div>
                  <a class='btn' href='/tv'>Open TV Cast</a>
                </div>
                <div class='section'>
                  <h2 style='margin-top:0;font-size:16px;'>Shared From Device</h2>
                  $rows
                </div>
                <div class='section'>
                  <h2 style='margin-top:0;font-size:16px;'>Send File To Phone</h2>
                  <form action='/upload' method='post' enctype='multipart/form-data'>
                    <input type='file' name='file' required />
                    <button class='btn' type='submit'>Upload To Phone</button>
                  </form>
                </div>
              </div>
            </body>
            </html>
        """.trimIndent()

        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.write(bytes)
    }

    private fun serveFileHeadersOnly(output: OutputStream, item: SharedFileItem) {
        val total = resolveFileSize(item.uri, item.sizeBytes)
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: ${item.mimeType}\r\n")
            append("Accept-Ranges: bytes\r\n")
            if (total > 0) append("Content-Length: $total\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
    }

    private fun serveFile(output: OutputStream, item: SharedFileItem, rangeHeader: String?) {
        val total = resolveFileSize(item.uri, item.sizeBytes)
        val resolver = context.contentResolver
        val stream = resolver.openInputStream(item.uri) ?: run {
            sendSimpleResponse(output, 404, "Not Found", "Unable to open URI")
            return
        }

        stream.use { input ->
            if (rangeHeader != null && rangeHeader.startsWith("bytes=") && total > 0) {
                val rangeSpec = rangeHeader.removePrefix("bytes=").substringBefore(",").trim()
                val bounds = rangeSpec.split("-")
                val startStr = bounds.getOrNull(0)?.trim().orEmpty()
                val endStr = bounds.getOrNull(1)?.trim().orEmpty()
                val (start, end) = if (startStr.isEmpty() && endStr.isNotEmpty()) {
                    val suffix = endStr.toLongOrNull() ?: 0L
                    (total - suffix).coerceAtLeast(0L) to (total - 1)
                } else {
                    val s = startStr.toLongOrNull() ?: 0L
                    val e = endStr.toLongOrNull()?.coerceAtMost(total - 1) ?: (total - 1)
                    s to e
                }
                if (start !in 0..end || start >= total) {
                    val headers = "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$total\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    output.write(headers.toByteArray(StandardCharsets.US_ASCII))
                    return
                }
                val length = end - start + 1
                skipFully(input, start)
                val headers = buildString {
                    append("HTTP/1.1 206 Partial Content\r\n")
                    append("Content-Type: ${item.mimeType}\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Range: bytes $start-$end/$total\r\n")
                    append("Content-Length: $length\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(headers.toByteArray(StandardCharsets.US_ASCII))
                copyBounded(input, output, length)
                _status.update { it.copy(lastEvent = "Streamed ${item.name}") }
                return
            }

            val headers = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: ${item.mimeType}\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Disposition: inline; filename=\"${item.name.replace("\"", "")}\"\r\n")
                if (total > 0) append("Content-Length: $total\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(headers.toByteArray(StandardCharsets.US_ASCII))
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
            }
            _status.value = _status.value.copy(lastEvent = "Sent ${item.name}")
            onFileTransferEvent?.invoke(item.name, total, "SENT")
        }
    }

    private fun handleUpload(input: BufferedInputStream, output: OutputStream, headers: Map<String, String>) {
        val contentType = headers["content-type"].orEmpty()
        val contentLength = headers["content-length"]?.toLongOrNull() ?: -1L
        val boundary = contentType.substringAfter("boundary=", "").trim().trim('"')
        if (boundary.isEmpty() || contentLength <= 0L) {
            sendSimpleResponse(output, 400, "Bad Request", "Expected multipart upload")
            return
        }

        val maxUploadBytes = 50L * 1024 * 1024
        if (contentLength > maxUploadBytes) {
            sendSimpleResponse(output, 413, "Payload Too Large", "Max upload size is 50 MB")
            return
        }

        val bodyBytes = readFixedBytes(input, contentLength.toInt())
        val boundaryBytes = "--$boundary".toByteArray(StandardCharsets.ISO_8859_1)
        val headerEndMarker = "\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1)

        val partStart = indexOfBytes(bodyBytes, boundaryBytes, 0)
        if (partStart < 0) {
            sendSimpleResponse(output, 400, "Bad Request", "Malformed multipart body")
            return
        }
        val headersEnd = indexOfBytes(bodyBytes, headerEndMarker, partStart)
        if (headersEnd < 0) {
            sendSimpleResponse(output, 400, "Bad Request", "Missing part headers")
            return
        }

        val partHeaders = String(bodyBytes, partStart, headersEnd - partStart, StandardCharsets.UTF_8)
        val rawFileName = Regex("filename=\"([^\"]+)\"").find(partHeaders)?.groupValues?.get(1)
            ?: "upload_${System.currentTimeMillis()}.bin"
        val decodedName = runCatching { URLDecoder.decode(rawFileName, "UTF-8") }.getOrDefault(rawFileName)
        val cleanName = decodedName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "upload_${System.currentTimeMillis()}.bin" }

        val dataStart = headersEnd + 4
        val nextBoundary = indexOfBytes(bodyBytes, boundaryBytes, dataStart)
        val dataEnd = if (nextBoundary >= dataStart + 2) nextBoundary - 2 else bodyBytes.size
        if (dataEnd <= dataStart) {
            sendSimpleResponse(output, 400, "Bad Request", "Empty file payload")
            return
        }

        val receivedDir = File(context.filesDir, "received").apply { mkdirs() }
        val targetFile = File(receivedDir, cleanName)
        FileOutputStream(targetFile).use { fos ->
            fos.write(bodyBytes, dataStart, dataEnd - dataStart)
        }
        refreshReceivedFiles()
        val savedSize = targetFile.length()
        _status.value = _status.value.copy(lastEvent = "Received $cleanName (${formatBytes(savedSize)})")
        onFileTransferEvent?.invoke(cleanName, savedSize, "RECEIVED")

        val redirectHtml = """
            <!doctype html><html><body style='background:#0a0a0c;color:#f4f4f6;font-family:sans-serif;padding:32px;text-align:center'>
            <h2 style='color:#22c55e'>Received: ${escapeHtml(cleanName)}</h2>
            <p>${formatBytes(savedSize)} saved to ToolCuts Raft.</p>
            <a href='/' style='color:#ff4d6d'>&larr; Back to ToolCuts Drop</a>
            </body></html>
        """.trimIndent()
        val respBytes = redirectHtml.toByteArray(StandardCharsets.UTF_8)
        val respHeaders = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n"
        output.write(respHeaders.toByteArray(StandardCharsets.US_ASCII))
        output.write(respBytes)
    }

    private fun resolveFileSize(uri: Uri, fallback: Long): Long {
        if (fallback > 0) return fallback
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
    }

    private fun skipFully(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val skipBuf = ByteArray(8192)
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                val read = input.read(skipBuf, 0, minOf(skipBuf.size.toLong(), remaining).toInt())
                if (read <= 0) break
                remaining -= read
            }
        }
    }

    private fun copyBounded(input: InputStream, output: OutputStream, length: Long) {
        var remaining = length
        val buffer = ByteArray(64 * 1024)
        while (remaining > 0) {
            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
            val read = input.read(buffer, 0, toRead)
            if (read <= 0) break
            output.write(buffer, 0, read)
            remaining -= read
        }
    }

    private fun readFixedBytes(input: BufferedInputStream, total: Int): ByteArray {
        val out = ByteArrayOutputStream(total)
        val buf = ByteArray(16 * 1024)
        var remaining = total
        while (remaining > 0) {
            val read = input.read(buf, 0, minOf(buf.size, remaining))
            if (read <= 0) break
            out.write(buf, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, fromIndex: Int): Int {
        outer@ for (i in fromIndex..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream()
        var b = input.read()
        if (b == -1) return null
        while (b != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
            b = input.read()
        }
        return out.toString(StandardCharsets.US_ASCII.name())
    }

    private fun sendSimpleResponse(output: OutputStream, code: Int, reason: String, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val headers = "HTTP/1.1 $code $reason\r\nContent-Type: text/plain\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        if (bytes.isNotEmpty()) output.write(bytes)
    }

    private fun escapeHtml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
