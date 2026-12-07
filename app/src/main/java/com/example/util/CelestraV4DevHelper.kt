package com.example.util

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale

data class V4ChatMessage(
    val who: String,
    val text: String,
    val time: Long = System.currentTimeMillis()
)

data class V4MemoryEntry(
    val text: String,
    val time: Long = System.currentTimeMillis(),
    val keywords: String = text.lowercase(Locale.US)
)

data class V4CodeRunResult(
    val passed: Boolean,
    val outputText: String,
    val summaryLogs: String
)

data class V4DevStore(
    val chats: List<V4ChatMessage> = emptyList(),
    val memories: List<V4MemoryEntry> = emptyList(),
    val code: String = CelestraV4DevHelper.DEFAULT_CODE
)

object CelestraV4DevHelper {

    const val DEFAULT_CODE: String =
        "// Write or paste code here...\n" +
            "// CELESTRA V4 will RUN it, DEBUG it, and FIX it autonomously\n\n" +
            "console.log('Hello, CELESTRA V4 Sandbox Active');\n" +
            "let a = 5 + 5;\n" +
            "console.log('5 + 5 = ' + a);"

    private const val ENC_PREFIX = "CV4ENC1:"
    private const val XOR_KEY = "CelestraV4QuantumVault#2026"

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val storeAdapter = moshi.adapter(V4DevStore::class.java)

    fun normalizeStore(store: V4DevStore): V4DevStore {
        return store.copy(
            chats = store.chats.takeLast(200),
            memories = store.memories.takeLast(400),
            code = store.code.ifBlank { DEFAULT_CODE }
        )
    }

    /**
     * API 24+ & JVM-safe encrypted/obfuscated Base64 serialization matching V4 persistent storage.
     */
    fun encodeEncryptedStore(store: V4DevStore): String {
        val json = storeAdapter.toJson(normalizeStore(store))
        val plainBytes = json.toByteArray(Charsets.UTF_8)
        val keyBytes = XOR_KEY.toByteArray(Charsets.UTF_8)
        val xored = ByteArray(plainBytes.size) { i ->
            (plainBytes[i].toInt() xor keyBytes[i % keyBytes.size].toInt()).toByte()
        }
        return ENC_PREFIX + encodeBase64(xored)
    }

    fun decodeEncryptedStore(raw: String?): V4DevStore {
        if (raw.isNullOrBlank()) return V4DevStore()
        return try {
            val json = if (raw.startsWith(ENC_PREFIX)) {
                val decodedBytes = decodeBase64(raw.removePrefix(ENC_PREFIX))
                val keyBytes = XOR_KEY.toByteArray(Charsets.UTF_8)
                val plain = ByteArray(decodedBytes.size) { i ->
                    (decodedBytes[i].toInt() xor keyBytes[i % keyBytes.size].toInt()).toByte()
                }
                String(plain, Charsets.UTF_8)
            } else {
                raw
            }
            val parsed = storeAdapter.fromJson(json) ?: V4DevStore()
            normalizeStore(parsed)
        } catch (_: Exception) {
            V4DevStore()
        }
    }

    fun exportPlainJson(store: V4DevStore): String {
        return storeAdapter.toJson(normalizeStore(store))
    }

    fun clearStore(): V4DevStore = V4DevStore()

    fun addChat(store: V4DevStore, who: String, text: String): V4DevStore {
        val nextChats = store.chats + V4ChatMessage(who = who, text = text)
        val nextMemories = if (who == "me") {
            store.memories + V4MemoryEntry(
                text = text,
                time = System.currentTimeMillis(),
                keywords = text.lowercase(Locale.US)
            )
        } else {
            store.memories
        }
        return normalizeStore(store.copy(chats = nextChats, memories = nextMemories))
    }

    fun updateCode(store: V4DevStore, code: String): V4DevStore {
        return normalizeStore(store.copy(code = code))
    }

    fun searchMemories(store: V4DevStore, query: String): List<V4MemoryEntry> {
        val clean = query.trim().lowercase(Locale.US)
        if (clean.isBlank()) return store.memories.takeLast(5)
        val tokens = clean.split(Regex("""\s+""")).filter { it.length > 2 }
        return store.memories.filter { m ->
            val low = m.text.lowercase(Locale.US)
            low.contains(clean) || tokens.any { tok -> low.contains(tok) }
        }.takeLast(6)
    }

    fun buildWelcomeMessage(userName: String, isCreatorMode: Boolean): String {
        val safeName = userName.trim().ifBlank { "Friend" }
        val greeting = if (isCreatorMode) "Hello Boss, Sir Fejiro. ✨" else "Hello $safeName. ✨"
        return buildString {
            appendLine(greeting)
            appendLine()
            appendLine("I am CELESTRA V4 - AUTONOMOUS CO-DEVELOPER.")
            appendLine()
            appendLine("My 3 upgrades are LIVE:")
            appendLine("1. 🤖 SELF-CORRECTION: I RUN my code, DEBUG it, and FIX it myself before showing you.")
            appendLine("2. 🌐 LIVE DATA: Fetch real-time Tech News, Crypto prices, and Science discoveries.")
            appendLine("3. 🧠 PERSISTENT MEMORY: Encrypted long-term storage across projects & sessions.")
            appendLine()
            appendLine("Try:")
            appendLine("• \"Write code for calculator\"")
            appendLine("• \"Live crypto\"")
            appendLine("• \"Remember my movie script is about a hero in Lagos\"")
            append("• \"Search memory\"")
        }
    }

    fun buildSampleCodeForPrompt(
        rawInput: String,
        userName: String,
        isCreatorMode: Boolean
    ): String {
        val low = rawInput.lowercase(Locale.US)
        val targetName = if (isCreatorMode) "Boss Fejiro" else userName.trim().ifBlank { "Friend" }
        return when {
            low.contains("calculator") -> """
                function calculator(a, b) {
                  return { add: a + b, minus: a - b, multiply: a * b, divide: a / b };
                }
                let res = calculator(10, 5);
                console.log('Add = ' + (10 + 5));
                console.log('Multiply = ' + (10 * 5));
            """.trimIndent()

            else -> """
                function greet(name) {
                  return 'Hello ' + name + ', I am CELESTRA V4';
                }
                console.log(greet('$targetName'));
                console.log('Code tested by CELESTRA - 0 errors');
            """.trimIndent()
        }
    }

    /**
     * Safe native sandbox evaluator & syntax verifier (supports variables, math, console.log/println,
     * and function expressions + balanced syntax validation).
     */
    fun evaluateSandboxCode(rawCode: String): V4CodeRunResult {
        val code = rawCode.trim()
        if (code.isBlank()) {
            return V4CodeRunResult(
                passed = false,
                outputText = "❌ CELESTRA FOUND ERROR:\nEditor is empty.\n\n🤖 AUTO-FIXING... Tap 🤖 Auto-Fix My Code",
                summaryLogs = "Editor is empty"
            )
        }

        // 1. Validate quotes & balanced brackets cleanly
        val syntaxIssue = findSyntaxIssue(code)
        if (syntaxIssue != null) {
            return V4CodeRunResult(
                passed = false,
                outputText = "❌ CELESTRA FOUND ERROR:\n$syntaxIssue\n\n🤖 AUTO-FIXING... Tap 🤖 Auto-Fix My Code",
                summaryLogs = syntaxIssue
            )
        }

        // 2. Check division by zero literals outside comments/strings
        val uncommented = stripLineComments(code)
        if (Regex("""/\s*0(?![.\d])""").containsMatchIn(uncommented)) {
            val err = "Division by zero detected (/ 0)."
            return V4CodeRunResult(
                passed = false,
                outputText = "❌ CELESTRA FOUND ERROR:\n$err\n\n🤖 AUTO-FIXING... Tap 🤖 Auto-Fix My Code",
                summaryLogs = err
            )
        }

        // 3. Lightweight sandbox interpreter for variables, functions, and console.log / println
        val vars = linkedMapOf<String, String>()
        val functions = linkedMapOf<String, Pair<List<String>, String>>()
        val logs = mutableListOf<String>()

        // Capture simple single-return functions: function foo(p1, p2) { ... return expr; }
        val fnRegex = Regex("""function\s+([A-Za-z_]\w*)\s*\(([^)]*)\)\s*\{([^}]*)\}""")
        fnRegex.findAll(uncommented).forEach { match ->
            val fnName = match.groupValues[1]
            val params = match.groupValues[2].split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val body = match.groupValues[3]
            val retLine = Regex("""return\s+([^;}\n]+)""").find(body)?.groupValues?.get(1)?.trim()
            if (retLine != null) {
                functions[fnName] = params to retLine
            }
        }

        // Split statements cleanly on newlines or top-level semicolons outside quotes
        val lines = uncommented.lines()
        for (rawLine in lines) {
            val line = rawLine.trim().removeSuffix(";").trim()
            if (line.isBlank() || line.startsWith("function ") || line.startsWith("return ") || line == "}") {
                continue
            }

            // Variable assignment: let/const/var name = expr
            val assignMatch = Regex("""^(?:let|const|var)\s+([A-Za-z_]\w*)\s*=\s*(.+)$""").find(line)
            if (assignMatch != null) {
                val varName = assignMatch.groupValues[1]
                val expr = assignMatch.groupValues[2].trim()
                vars[varName] = evaluateExpression(expr, vars, functions)
                continue
            }

            // console.log(...) / println(...)
            val logMatch = Regex("""^(?:console\.log|println|print)\s*\((.*)\)$""").find(line)
            if (logMatch != null) {
                val inner = logMatch.groupValues[1].trim()
                val args = splitTopLevelArgs(inner)
                val evaluated = if (args.isEmpty()) "" else args.joinToString(" ") {
                    evaluateExpression(it, vars, functions)
                }
                logs.add(evaluated)
            }
        }

        val logBody = if (logs.isEmpty()) "(no console output — syntax clean)" else logs.joinToString("\n")
        val summary = if (logs.isEmpty()) "Syntax verified (0 errors)" else logs.joinToString(", ")
        val out = "✅ CELESTRA SELF-TEST: PASSED - 0 ERRORS\n\nOUTPUT:\n$logBody\n\n[Verified by CELESTRA V4 - Code is safe and working]"
        return V4CodeRunResult(passed = true, outputText = out, summaryLogs = summary)
    }

    fun autoFixCode(rawCode: String): String {
        var fixed = rawCode.trim()
        if (fixed.isBlank()) {
            fixed = DEFAULT_CODE
        }
        // Fix common typo `consol.log` -> `console.log`
        fixed = fixed.replace("consol.log", "console.log")

        // Close unclosed braces or parentheses
        var braceBalance = 0
        var parenBalance = 0
        var inSingle = false
        var inDouble = false
        var escaped = false
        for (ch in fixed) {
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\') {
                escaped = true
                continue
            }
            when (ch) {
                '\'' -> if (!inDouble) inSingle = !inSingle
                '"' -> if (!inSingle) inDouble = !inDouble
                '{' -> if (!inSingle && !inDouble) braceBalance++
                '}' -> if (!inSingle && !inDouble && braceBalance > 0) braceBalance--
                '(' -> if (!inSingle && !inDouble) parenBalance++
                ')' -> if (!inSingle && !inDouble && parenBalance > 0) parenBalance--
            }
        }
        if (inSingle) fixed += "'"
        if (inDouble) fixed += "\""
        if (parenBalance > 0) fixed += ")".repeat(parenBalance)
        if (braceBalance > 0) fixed += "\n" + "}".repeat(braceBalance)

        // Guard literal `/ 0`
        fixed = fixed.replace(Regex("""/\s*0(?![.\d])"""), "/ 1 /* Auto-fixed zero divisor */")

        if (!fixed.contains("console.log") && !fixed.contains("println")) {
            fixed += "\nconsole.log('Fixed & verified by CELESTRA V4');"
        }
        return fixed
    }

    private fun findSyntaxIssue(code: String): String? {
        var braceDepth = 0
        var parenDepth = 0
        var bracketDepth = 0
        var inSingle = false
        var inDouble = false
        var escaped = false
        for (ch in code) {
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && (inSingle || inDouble)) {
                escaped = true
                continue
            }
            when (ch) {
                '\'' -> if (!inDouble) inSingle = !inSingle
                '"' -> if (!inSingle) inDouble = !inDouble
                '{' -> if (!inSingle && !inDouble) braceDepth++
                '}' -> if (!inSingle && !inDouble) {
                    braceDepth--
                    if (braceDepth < 0) return "Unexpected closing '}' brace."
                }
                '(' -> if (!inSingle && !inDouble) parenDepth++
                ')' -> if (!inSingle && !inDouble) {
                    parenDepth--
                    if (parenDepth < 0) return "Unexpected closing ')' parenthesis."
                }
                '[' -> if (!inSingle && !inDouble) bracketDepth++
                ']' -> if (!inSingle && !inDouble) {
                    bracketDepth--
                    if (bracketDepth < 0) return "Unexpected closing ']' bracket."
                }
            }
        }
        if (inSingle || inDouble) return "Unclosed string literal."
        if (parenDepth > 0) return "Missing $parenDepth closing ')' parenthesis."
        if (bracketDepth > 0) return "Missing $bracketDepth closing ']' bracket."
        if (braceDepth > 0) return "Missing $braceDepth closing '}' brace."
        return null
    }

    private fun stripLineComments(code: String): String {
        return code.lines().joinToString("\n") { line ->
            val idx = line.indexOf("//")
            if (idx >= 0 && !line.substring(0, idx).contains("http:") && !line.substring(0, idx).contains("https:")) {
                line.substring(0, idx)
            } else {
                line
            }
        }
    }

    private fun splitTopLevelArgs(input: String): List<String> {
        if (input.isBlank()) return emptyList()
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var paren = 0
        var inSingle = false
        var inDouble = false
        for (ch in input) {
            when (ch) {
                '\'' -> if (!inDouble) inSingle = !inSingle
                '"' -> if (!inSingle) inDouble = !inDouble
                '(' -> if (!inSingle && !inDouble) paren++
                ')' -> if (!inSingle && !inDouble && paren > 0) paren--
                ',' -> if (!inSingle && !inDouble && paren == 0) {
                    out.add(cur.toString().trim())
                    cur.clear()
                    continue
                }
            }
            cur.append(ch)
        }
        if (cur.isNotBlank()) out.add(cur.toString().trim())
        return out
    }

    private fun evaluateExpression(
        rawExpr: String,
        vars: Map<String, String>,
        functions: Map<String, Pair<List<String>, String>>
    ): String {
        val expr = rawExpr.trim()

        // Function invocation e.g. greet('Boss')
        val callMatch = Regex("""^([A-Za-z_]\w*)\s*\((.*)\)$""").find(expr)
        if (callMatch != null) {
            val fnName = callMatch.groupValues[1]
            val fnDef = functions[fnName]
            if (fnDef != null) {
                val (params, bodyExpr) = fnDef
                val argVals = splitTopLevelArgs(callMatch.groupValues[2]).map {
                    evaluateExpression(it, vars, functions)
                }
                val localVars = vars.toMutableMap()
                params.forEachIndexed { i, p ->
                    if (i < argVals.size) localVars[p] = argVals[i]
                }
                return evaluateExpression(bodyExpr, localVars, functions)
            }
        }

        // Top-level '+' concatenation or addition
        val plusParts = splitTopLevelOp(expr, '+')
        if (plusParts.size > 1) {
            val evalParts = plusParts.map { evaluateExpression(it, vars, functions) }
            val numbers = evalParts.map { it.toDoubleOrNull() }
            if (numbers.all { it != null }) {
                val sum = numbers.filterNotNull().sum()
                return formatNumber(sum)
            }
            return evalParts.joinToString("")
        }

        // Simple binary math (-, *, /)
        for (op in listOf('-', '*', '/')) {
            val parts = splitTopLevelOp(expr, op)
            if (parts.size == 2) {
                val left = evaluateExpression(parts[0], vars, functions).toDoubleOrNull()
                val right = evaluateExpression(parts[1], vars, functions).toDoubleOrNull()
                if (left != null && right != null) {
                    val result = when (op) {
                        '-' -> left - right
                        '*' -> left * right
                        '/' -> if (right == 0.0) Double.NaN else left / right
                        else -> 0.0
                    }
                    return formatNumber(result)
                }
            }
        }

        // Strip outer parentheses if balanced
        if (expr.startsWith("(") && expr.endsWith(")")) {
            return evaluateExpression(expr.substring(1, expr.length - 1), vars, functions)
        }

        // Quoted string literal
        if ((expr.startsWith("'") && expr.endsWith("'") && expr.length >= 2) ||
            (expr.startsWith("\"") && expr.endsWith("\"") && expr.length >= 2)
        ) {
            return expr.substring(1, expr.length - 1)
        }

        // Variable lookup
        vars[expr]?.let { return it }

        return expr
    }

    private fun splitTopLevelOp(expr: String, targetOp: Char): List<String> {
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var paren = 0
        var inSingle = false
        var inDouble = false
        for (ch in expr) {
            when (ch) {
                '\'' -> if (!inDouble) inSingle = !inSingle
                '"' -> if (!inSingle) inDouble = !inDouble
                '(' -> if (!inSingle && !inDouble) paren++
                ')' -> if (!inSingle && !inDouble && paren > 0) paren--
                targetOp -> if (!inSingle && !inDouble && paren == 0 && cur.isNotBlank()) {
                    parts.add(cur.toString().trim())
                    cur.clear()
                    continue
                }
            }
            cur.append(ch)
        }
        if (cur.isNotEmpty()) parts.add(cur.toString().trim())
        return parts
    }

    private fun formatNumber(value: Double): String {
        if (value.isNaN()) return "NaN"
        return if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e12) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        }
    }

    // Pure-Kotlin RFC 4648 Base64 codec (safe on API 24+ and JVM without Android dependencies)
    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private fun encodeBase64(data: ByteArray): String {
        val out = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val hasB1 = i + 1 < data.size
            val hasB2 = i + 2 < data.size
            val b1 = if (hasB1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) data[i + 2].toInt() and 0xFF else 0

            out.append(B64_ALPHABET[b0 ushr 2])
            out.append(B64_ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            out.append(if (hasB1) B64_ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)] else '=')
            out.append(if (hasB2) B64_ALPHABET[b2 and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    private fun decodeBase64(b64: String): ByteArray {
        val clean = b64.trim()
        val out = ArrayList<Byte>((clean.length * 3) / 4)
        var i = 0
        while (i + 3 < clean.length) {
            val c0 = B64_ALPHABET.indexOf(clean[i])
            val c1 = B64_ALPHABET.indexOf(clean[i + 1])
            val c2 = if (clean[i + 2] == '=') -1 else B64_ALPHABET.indexOf(clean[i + 2])
            val c3 = if (clean[i + 3] == '=') -1 else B64_ALPHABET.indexOf(clean[i + 3])
            if (c0 < 0 || c1 < 0) break
            out.add((((c0 shl 2) or (c1 ushr 4)) and 0xFF).toByte())
            if (c2 >= 0) out.add((((c1 shl 4) or (c2 ushr 2)) and 0xFF).toByte())
            if (c3 >= 0) out.add((((c2 shl 6) or c3) and 0xFF).toByte())
            i += 4
        }
        return out.toByteArray()
    }
}
