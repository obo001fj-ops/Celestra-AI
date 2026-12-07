package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.domain.AstrelSavedCode
import com.example.domain.SandboxCodeType
import com.example.ui.theme.AstrelAmber
import com.example.ui.theme.AstrelBodyText
import com.example.ui.theme.AstrelCardBg
import com.example.ui.theme.AstrelCardBorder
import com.example.ui.theme.AstrelChipBg
import com.example.ui.theme.AstrelCodeMint
import com.example.ui.theme.AstrelCyanGlow
import com.example.ui.theme.AstrelDeepOrange
import com.example.ui.theme.AstrelEmerald
import com.example.ui.theme.AstrelInputBg
import com.example.ui.theme.AstrelInputBorder
import com.example.ui.theme.AstrelRose
import com.example.ui.theme.AstrelSubtleText
import com.example.ui.theme.AstrelTextMuted
import com.example.ui.theme.AstrelViolet
import com.example.util.AstrelPersistenceHelper
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AstrelMemoryPanel(
    memories: Map<String, String>,
    chatCount: Int,
    onSaveMemory: (String, String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearAll: () -> Unit
) {
    var memKey by remember { mutableStateOf("") }
    var memVal by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var showConfirmClear by remember { mutableStateOf(false) }
    val filteredMemories = remember(memories, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) memories
        else memories.filter { (k, v) ->
            k.contains(q, ignoreCase = true) || v.contains(q, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AstrelCardBg)
            .border(1.dp, AstrelCardBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "🧠 Big Memory: ${memories.size} item(s) • $chatCount message(s) • Tap pill to edit",
            color = AstrelCodeMint,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = "Search memory", tint = AstrelSubtleText, modifier = Modifier.size(18.dp))
            },
            placeholder = {
                Text("Search memory...", color = AstrelSubtleText, fontSize = 14.sp)
            },
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            singleLine = true,
            colors = astrelInputColors(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("astrel_mem_search_input")
        )

        OutlinedTextField(
            value = memKey,
            onValueChange = { memKey = it },
            placeholder = {
                Text("What should I remember? e.g. My project, Color", color = AstrelSubtleText, fontSize = 14.sp)
            },
            textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
            singleLine = true,
            colors = astrelInputColors(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("astrel_mem_key_input")
        )

        OutlinedTextField(
            value = memVal,
            onValueChange = { memVal = it },
            placeholder = {
                Text("Value... e.g. CELESTRA scanner", color = AstrelSubtleText, fontSize = 14.sp)
            },
            textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
            singleLine = true,
            colors = astrelInputColors(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("astrel_mem_val_input")
        )

        Button(
            onClick = {
                if (memKey.isNotBlank() && memVal.isNotBlank()) {
                    onSaveMemory(memKey, memVal)
                    memKey = ""
                    memVal = ""
                }
            },
            enabled = memKey.isNotBlank() && memVal.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = AstrelEmerald),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("astrel_save_memory_button")
        ) {
            Text("💾 Remember This Forever", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
        }

        Button(
            onClick = { showConfirmClear = true },
            colors = ButtonDefaults.buttonColors(containerColor = AstrelDeepOrange),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("astrel_clear_memory_button")
        ) {
            Text("🗑️ Forget Custom Items", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }

        if (filteredMemories.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                filteredMemories.forEach { (k, v) ->
                    val isLockedCreator = k.equals(AstrelPersistenceHelper.DEFAULT_CREATOR_KEY, ignoreCase = true)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(AstrelChipBg)
                            .border(1.dp, AstrelInputBorder, RoundedCornerShape(20.dp))
                            .clickable(enabled = !isLockedCreator) {
                                memKey = k
                                memVal = v
                            }
                            .padding(start = 10.dp, end = if (isLockedCreator) 10.dp else 4.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "$k: $v",
                            color = Color.White,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!isLockedCreator) {
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = { onDeleteMemory(k) },
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Delete memory $k",
                                    tint = AstrelSubtleText,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        } else if (searchQuery.isNotBlank()) {
            Text(
                text = "No memory items match \"$searchQuery\".",
                color = AstrelSubtleText,
                fontSize = 12.sp
            )
        }
    }

    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            containerColor = AstrelCardBg,
            title = { Text("Clear saved memory?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This clears your saved items and chat history. CELESTRA will always remember creator Fejiro.",
                    color = AstrelBodyText,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showConfirmClear = false
                    onClearAll()
                }) {
                    Text("Clear", color = AstrelRose, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClear = false }) {
                    Text("Cancel", color = AstrelSubtleText)
                }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AstrelSandboxPanel(
    codeInput: String,
    onCodeInputChange: (String) -> Unit,
    savedCodes: List<AstrelSavedCode>,
    onSaveCode: (String, String) -> Unit,
    onRecordAutoMemory: (String, String) -> Unit,
    onAskSharpBrainAboutCode: (String) -> Unit = {}
) {
    var codeType by remember { mutableStateOf(SandboxCodeType.HTML) }
    var sandboxOutput by remember { mutableStateOf<String?>(null) }
    var sandboxError by remember { mutableStateOf(false) }
    var showPreviewFrame by remember { mutableStateOf(false) }
    var runNonce by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    LaunchedEffect(runNonce, webViewRef) {
        if (runNonce <= 0) return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        val code = codeInput
        if (code.isBlank()) return@LaunchedEffect

        if (codeType == SandboxCodeType.JS) {
            showPreviewFrame = false
            val escapedCode = JSONObject.quote(code)
            val jsRunner = """
                (function(){
                  var __logs = [];
                  var __origLog = console.log;
                  console.log = function(){
                    __logs.push(Array.prototype.slice.call(arguments).map(function(x){
                      try { return typeof x === 'object' ? JSON.stringify(x) : String(x); } catch(e) { return String(x); }
                    }).join(' '));
                  };
                  try {
                    var __res = eval($escapedCode);
                    console.log = __origLog;
                    var out = (__res === undefined)
                      ? (__logs.length ? __logs.join('\n') : 'Executed (no return value)')
                      : (__logs.length ? __logs.join('\n') + '\nResult: ' + String(__res) : String(__res));
                    return JSON.stringify({ok: true, output: out});
                  } catch(e) {
                    console.log = __origLog;
                    return JSON.stringify({ok: false, error: (e && e.message) ? e.message : String(e)});
                  }
                })()
            """.trimIndent()
            wv.evaluateJavascript(jsRunner) { rawJson ->
                val parsed = try {
                    val unquoted = if (rawJson != null && rawJson.startsWith("\"") && rawJson.endsWith("\"")) {
                        JSONObject("{\"v\":$rawJson}").getString("v")
                    } else {
                        rawJson.orEmpty()
                    }
                    val obj = JSONObject(unquoted)
                    if (obj.optBoolean("ok", false)) {
                        sandboxError = false
                        "✅ Ran safely!\n\nResult: ${obj.optString("output", "Done")}"
                    } else {
                        sandboxError = true
                        "⚠️ Small error:\n\n${obj.optString("error", "Unknown error")}"
                    }
                } catch (e: Exception) {
                    sandboxError = false
                    "✅ Ran safely!\n\nResult: ${rawJson ?: "Done"}"
                }
                sandboxOutput = parsed
                onRecordAutoMemory("Last Code", code.take(100))
            }
        } else {
            showPreviewFrame = true
            sandboxError = false
            sandboxOutput = "✅ Ran safely in sandboxed preview below."
            val wrappedHtml = if (codeType == SandboxCodeType.CSS && !code.contains("<html", ignoreCase = true)) {
                "<html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head><body style='font-family:sans-serif;padding:12px;'>$code</body></html>"
            } else {
                code
            }
            wv.loadDataWithBaseURL(null, wrappedHtml, "text/html", "UTF-8", null)
            onRecordAutoMemory("Last Code", code.take(100))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AstrelCardBg)
            .border(1.dp, AstrelCardBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Paste HTML, CSS, or JavaScript. It runs safely inside an isolated sandbox.",
            color = AstrelTextMuted,
            fontSize = 13.sp
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SandboxCodeType.entries.forEach { t ->
                val selected = codeType == t
                FilterChip(
                    selected = selected,
                    onClick = { codeType = t },
                    label = { Text(t.label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AstrelViolet,
                        selectedLabelColor = Color.White,
                        containerColor = AstrelChipBg,
                        labelColor = AstrelTextMuted
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = AstrelInputBorder,
                        selectedBorderColor = AstrelViolet
                    )
                )
            }
        }

        OutlinedTextField(
            value = codeInput,
            onValueChange = onCodeInputChange,
            placeholder = {
                Text(
                    if (codeType == SandboxCodeType.JS) "e.g. 25 * 4 + 10" else "e.g. <h1 style='color:#7c5cff'>Hello Sandbox!</h1>",
                    color = AstrelSubtleText,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )
            },
            textStyle = TextStyle(color = AstrelCodeMint, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
            minLines = 4,
            maxLines = 7,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = AstrelInputBg,
                unfocusedContainerColor = AstrelInputBg,
                focusedTextColor = AstrelCodeMint,
                unfocusedTextColor = AstrelCodeMint,
                focusedBorderColor = AstrelViolet,
                unfocusedBorderColor = AstrelInputBorder
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("astrel_sandbox_code_input")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val sample = when (codeType) {
                        SandboxCodeType.JS -> "const items = [10, 20, 30];\nitems.reduce((a, b) => a + b, 0);"
                        SandboxCodeType.CSS -> "<style>body{background:#050816;color:#7cffb2;text-align:center} .box{border:2px solid #7c5cff;padding:16px;border-radius:12px}</style>\n<div class='box'><h2>CELESTRA CSS Box</h2><p>Live styled preview</p></div>"
                        SandboxCodeType.HTML -> "<h2 style='color:#7c5cff'>Hello from CELESTRA Sandbox</h2><p>Running HTML safely on Android!</p><button onclick=\"document.getElementById('out').innerText='Clicked!'\">Tap me</button><div id='out'></div>"
                    }
                    onCodeInputChange(sample)
                },
                border = BorderStroke(1.dp, AstrelInputBorder),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Sample", color = AstrelTextMuted, fontSize = 12.sp)
            }

            Button(
                onClick = { runNonce++ },
                enabled = codeInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = AstrelViolet),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("astrel_run_code_button")
            ) {
                Text("▶️ RUN CODE NOW", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
            }
        }

        Button(
            onClick = { onSaveCode(codeType.label, codeInput) },
            enabled = codeInput.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = AstrelEmerald),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("astrel_save_code_button")
        ) {
            Text(
                "💾 Save Code To Memory (${savedCodes.size} saved)",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }

        OutlinedButton(
            onClick = { onAskSharpBrainAboutCode(codeInput) },
            enabled = codeInput.isNotBlank(),
            border = BorderStroke(1.dp, AstrelCyanGlow),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("astrel_sandbox_sharp_brain_button")
        ) {
            Text(
                "🧠 Explain / Fix Code with Sharp Brain",
                color = AstrelCyanGlow,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }

        if (savedCodes.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                savedCodes.take(5).forEach { entry ->
                    FilterChip(
                        selected = false,
                        onClick = { onCodeInputChange(entry.code) },
                        label = {
                            Text(
                                "${entry.codeType.substringBefore(" ")} • ${entry.code.take(18).replace("\n", " ")}",
                                fontSize = 11.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = AstrelChipBg,
                            labelColor = AstrelCodeMint
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = AstrelInputBorder
                        )
                    )
                }
            }
        }

        if (sandboxOutput != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AstrelChipBg)
                    .border(1.dp, if (sandboxError) AstrelAmber else AstrelInputBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = sandboxOutput.orEmpty(),
                    color = if (sandboxError) AstrelAmber else AstrelBodyText,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
        }

        // Sandboxed WebView kept attached for instant JS evaluation and visible when HTML/CSS preview is active
        val webViewHeight = if (showPreviewFrame) 220.dp else 1.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(webViewHeight)
                .clip(RoundedCornerShape(12.dp))
                .border(
                    width = if (showPreviewFrame) 2.dp else 0.dp,
                    color = if (showPreviewFrame) AstrelInputBorder else Color.Transparent,
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.domStorageEnabled = false
                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                // Prevent external redirects inside sandbox preview
                                return true
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                if (consoleMessage?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                    sandboxError = true
                                    sandboxOutput = "⚠️ Error line ${consoleMessage.lineNumber()}: ${consoleMessage.message()}"
                                }
                                return true
                            }
                        }
                        loadDataWithBaseURL(null, "<html><body></body></html>", "text/html", "UTF-8", null)
                        webViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private enum class AstrelMakeArtifact {
    NONE, THREE_D, IMAGE, SOUND
}

@Composable
fun AstrelMakePanel(
    userDisplayName: String,
    onPlayTone: (Double) -> Unit,
    onSpeakText: (String) -> Unit,
    onRecordAutoMemory: (String, String) -> Unit,
    onLoadCodeToSandbox: (String) -> Unit
) {
    val context = LocalContext.current
    var makeText by remember { mutableStateOf("") }
    var activeArtifact by remember { mutableStateOf(AstrelMakeArtifact.NONE) }
    var makeStatus by remember { mutableStateOf<String?>(null) }
    var generatedPosterBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var uploadedImageBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // 3D rotation & sound wave animation state
    var rotX by remember { mutableFloatStateOf(0.45f) }
    var rotY by remember { mutableFloatStateOf(0.65f) }
    var wavePhase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(activeArtifact) {
        while (activeArtifact == AstrelMakeArtifact.THREE_D || activeArtifact == AstrelMakeArtifact.SOUND) {
            delay(28L)
            rotX += 0.022f
            rotY += 0.028f
            wavePhase += 0.22f
        }
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val resolver = context.contentResolver
        var fileName = "selected_file"
        var fileSize = 0L
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (cursor.moveToFirst()) {
                if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                if (sizeIdx >= 0) fileSize = cursor.getLong(sizeIdx)
            }
        }
        val mime = resolver.getType(uri) ?: "text/plain"
        onRecordAutoMemory("Last File", fileName)

        if (mime.startsWith("image/")) {
            uploadedImageBitmap = try {
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } catch (_: Exception) {
                null
            }
            makeStatus = "✅ Loaded image: $fileName ($fileSize bytes). Saved to memory."
        } else {
            uploadedImageBitmap = null
            if (mime.startsWith("text/") || fileName.endsWith(".html", true) || fileName.endsWith(".js", true)) {
                val textContent = try {
                    resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText().take(2000) }.orEmpty()
                } catch (_: Exception) {
                    ""
                }
                if (textContent.isNotBlank()) {
                    onLoadCodeToSandbox(textContent)
                }
                makeStatus = "✅ Loaded code/text file: $fileName ($fileSize bytes) into Run Code Sandbox."
            } else {
                makeStatus = "✅ Loaded media file: $fileName ($mime, $fileSize bytes). Saved to memory."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AstrelCardBg)
            .border(1.dp, AstrelCardBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Create interactive 3D wireframes, custom graphic posters, synthesized sound waves, or read files.",
            color = AstrelTextMuted,
            fontSize = 13.sp
        )

        OutlinedTextField(
            value = makeText,
            onValueChange = { makeText = it },
            placeholder = {
                Text("What should I make? e.g. cosmic shield, hello", color = AstrelSubtleText, fontSize = 14.sp)
            },
            textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
            singleLine = true,
            colors = astrelInputColors(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("astrel_make_text_input")
        )

        Button(
            onClick = {
                val label = makeText.trim().ifBlank { "CELESTRA" }
                activeArtifact = AstrelMakeArtifact.THREE_D
                makeStatus = "✅ Live 3D Wireframe ready ($label).\nPurple Cube = CELESTRA • Cyan Sphere = Astrel.\nDrag inside canvas to rotate!"
                onRecordAutoMemory("Last 3D", label)
            },
            colors = ButtonDefaults.buttonColors(containerColor = AstrelViolet),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("astrel_make_3d_button")
        ) {
            Text("🧊 MAKE 3D NOW", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
        }

        Button(
            onClick = {
                val label = makeText.trim().ifBlank { "CELESTRA" }
                val safeOwner = userDisplayName.trim().ifBlank { "Friend" }
                generatedPosterBitmap = renderAstrelPosterBitmap(label, safeOwner)
                activeArtifact = AstrelMakeArtifact.IMAGE
                makeStatus = "✅ Created poster image for \"$label\"!"
                onRecordAutoMemory("Last Image", label)
            },
            colors = ButtonDefaults.buttonColors(containerColor = AstrelEmerald),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("astrel_make_image_button")
        ) {
            Text("🖼️ MAKE IMAGE NOW", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    activeArtifact = AstrelMakeArtifact.SOUND
                    onPlayTone(440.0)
                    makeStatus = "✅ Playing 440Hz tone & rendering live waveform!"
                },
                border = BorderStroke(1.dp, AstrelInputBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("astrel_make_sound_button")
            ) {
                Text("🔊 SOUND / WAVE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            OutlinedButton(
                onClick = {
                    val textToSpeak = makeText.trim().ifBlank { "Hello! I am CELESTRA Astrel." }
                    onSpeakText(textToSpeak)
                    makeStatus = "🗣️ Speaking: \"$textToSpeak\""
                },
                border = BorderStroke(1.dp, AstrelInputBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("astrel_speak_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak text", tint = AstrelCyanGlow, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Voice", color = AstrelCyanGlow, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        OutlinedButton(
            onClick = {
                openFileLauncher.launch(arrayOf("image/*", "audio/*", "video/*", "text/*"))
            },
            border = BorderStroke(1.dp, AstrelInputBorder),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("astrel_pick_file_button")
        ) {
            Icon(Icons.Default.UploadFile, contentDescription = "Open file", tint = AstrelCodeMint, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("📂 Open Image / Audio / Code File", color = AstrelCodeMint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }

        if (makeStatus != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AstrelChipBg)
                    .border(1.dp, AstrelInputBorder, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Text(makeStatus.orEmpty(), color = AstrelBodyText, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }

        when (activeArtifact) {
            AstrelMakeArtifact.THREE_D -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black)
                        .border(1.dp, AstrelInputBorder, RoundedCornerShape(12.dp))
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                rotY += dragAmount.x * 0.012f
                                rotX += dragAmount.y * 0.012f
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val scale = minOf(size.width, size.height) * 0.25f

                        // 1. Central Wireframe Cube (CELESTRA Violet)
                        val verts = arrayOf(
                            floatArrayOf(-1f, -1f, -1f), floatArrayOf(1f, -1f, -1f),
                            floatArrayOf(1f, 1f, -1f), floatArrayOf(-1f, 1f, -1f),
                            floatArrayOf(-1f, -1f, 1f), floatArrayOf(1f, -1f, 1f),
                            floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, 1f, 1f)
                        )
                        val cosY = cos(rotY)
                        val sinY = sin(rotY)
                        val cosX = cos(rotX)
                        val sinX = sin(rotX)

                        val proj = verts.map { v ->
                            val x1 = v[0] * cosY - v[2] * sinY
                            val z1 = v[0] * sinY + v[2] * cosY
                            val y2 = v[1] * cosX - z1 * sinX
                            val z2 = v[1] * sinX + z1 * cosX
                            val persp = 3.6f / (4.4f - z2)
                            Offset(cx + x1 * scale * persp, cy + y2 * scale * persp)
                        }
                        val edges = arrayOf(
                            0 to 1, 1 to 2, 2 to 3, 3 to 0,
                            4 to 5, 5 to 6, 6 to 7, 7 to 4,
                            0 to 4, 1 to 5, 2 to 6, 3 to 7
                        )
                        edges.forEach { (a, b) ->
                            drawLine(
                                color = AstrelViolet,
                                start = proj[a],
                                end = proj[b],
                                strokeWidth = 3.5f
                            )
                        }

                        // 2. Orbiting Wireframe Ring/Sphere (Astrel Cyan)
                        val orbitRadius = 1.65f
                        val sx = cos(rotY * 1.4f) * orbitRadius
                        val sz = sin(rotY * 1.4f) * orbitRadius
                        val sPersp = 3.6f / (4.4f - sz)
                        val sphereCenter = Offset(cx + sx * scale * sPersp, cy + sin(rotX) * 0.45f * scale)
                        val sphereR = scale * 0.42f * sPersp
                        drawCircle(
                            color = AstrelCyanGlow,
                            radius = sphereR,
                            center = sphereCenter,
                            style = Stroke(width = 2.5f)
                        )
                        drawCircle(
                            color = AstrelCyanGlow.copy(alpha = 0.55f),
                            radius = sphereR * 0.65f,
                            center = sphereCenter,
                            style = Stroke(width = 1.5f)
                        )
                    }
                    Text(
                        text = makeText.trim().ifBlank { "CELESTRA 3D" },
                        color = AstrelCodeMint,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp)
                    )
                }
            }

            AstrelMakeArtifact.IMAGE -> {
                generatedPosterBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Generated poster image",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, AstrelInputBorder, RoundedCornerShape(12.dp))
                    )
                }
            }

            AstrelMakeArtifact.SOUND -> {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black)
                        .border(1.dp, AstrelInputBorder, RoundedCornerShape(12.dp))
                ) {
                    val midY = size.height / 2f
                    val path = Path()
                    val steps = 120
                    for (i in 0..steps) {
                        val x = (i.toFloat() / steps) * size.width
                        val y = midY + sin(x * 0.045f + wavePhase) * (size.height * 0.34f) * sin((i.toFloat() / steps) * 3.14159f)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path = path, color = AstrelCyanGlow, style = Stroke(width = 4f))
                }
            }

            AstrelMakeArtifact.NONE -> Unit
        }

        uploadedImageBitmap?.let { uploaded ->
            Image(
                bitmap = uploaded.asImageBitmap(),
                contentDescription = "Opened image preview",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, AstrelInputBorder, RoundedCornerShape(12.dp))
            )
        }
    }
}

private fun renderAstrelPosterBitmap(headline: String, ownerName: String): Bitmap {
    val width = 900
    val height = 460
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)

    val bgPaint = Paint().apply {
        shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(0xFF7C5CFF.toInt(), 0xFF00E5FF.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 72f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 34f
        textAlign = Paint.Align.CENTER
    }
    val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE8EAF5.toInt()
        textSize = 24f
        textAlign = Paint.Align.CENTER
    }

    canvas.drawText(headline.take(22), width / 2f, height * 0.45f, titlePaint)
    canvas.drawText("Made by CELESTRA for $ownerName", width / 2f, height * 0.65f, subPaint)
    val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
    canvas.drawText("ASTREL v11 • $stamp", width / 2f, height * 0.80f, stampPaint)
    return bmp
}

@Composable
fun AstrelVisionPanel(
    isLoading: Boolean,
    visionStatus: String?,
    onAnalyzePhoto: (Uri, String) -> Unit,
    onOpenLiveCamera: () -> Unit
) {
    val context = LocalContext.current
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var visionQuestion by remember { mutableStateOf("") }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedUri = uri
            previewBitmap = try {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AstrelCardBg)
            .border(1.dp, AstrelCardBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "👁️ Vision: Pick any photo for instant AI + on-device inspection, or launch Live Camera.",
            color = AstrelCodeMint,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = AstrelViolet),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("astrel_vision_pick_photo_button")
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = "Pick photo", tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pick Photo", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            OutlinedButton(
                onClick = onOpenLiveCamera,
                border = BorderStroke(1.dp, AstrelCyanGlow),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("astrel_vision_live_camera_button")
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = "Open live camera", tint = AstrelCyanGlow, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Live Camera", color = AstrelCyanGlow, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        previewBitmap?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Selected vision photo preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 170.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, AstrelInputBorder, RoundedCornerShape(12.dp))
            )
        }

        OutlinedTextField(
            value = visionQuestion,
            onValueChange = { visionQuestion = it },
            placeholder = {
                Text("Optional question... e.g. Is this link safe or what is this?", color = AstrelSubtleText, fontSize = 13.sp)
            },
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            singleLine = true,
            colors = astrelInputColors(),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("astrel_vision_question_input")
        )

        Button(
            onClick = {
                selectedUri?.let { uri -> onAnalyzePhoto(uri, visionQuestion) }
            },
            enabled = selectedUri != null && !isLoading,
            colors = ButtonDefaults.buttonColors(containerColor = AstrelEmerald),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("astrel_vision_analyze_button")
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Analyzing...", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
            } else {
                Text("👁️ ANALYZE PHOTO NOW", color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
            }
        }

        if (!visionStatus.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AstrelChipBg)
                    .border(1.dp, AstrelInputBorder, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Text(
                    text = visionStatus,
                    color = AstrelBodyText,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
        }
    }
}

@Composable
private fun astrelInputColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = AstrelInputBg,
    unfocusedContainerColor = AstrelInputBg,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = AstrelViolet,
    unfocusedBorderColor = AstrelInputBorder,
    cursorColor = AstrelViolet
)
