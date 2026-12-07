/* ============================================================
   CELESTRA SUBCONSCIOUS ENGINE 2.0 (Node.js ESM Module)
   COMPLETE UNIFIED IMPLEMENTATION

   Includes:
   1. Silent observation
   2. Mood detection
   3. Pattern recognition
   4. Associative memory
   5. Background consolidation
   6. Memory decay
   7. Proactive intuition
   8. Persistent storage (localStorage / injected store)
   9. Automatic AI pre-response integration
   10. Automatic post-response observation
============================================================ */

export class SubconsciousCore {
  constructor(autoConsolidateMs = 15000, storage = null, nowProvider = () => Date.now()) {
    this.autoConsolidateMs = autoConsolidateMs;
    this.storage = storage;
    this.nowProvider = nowProvider;
    this.storageKey = "celestra_subconscious_v2";
    this.traces = [];
    this.patterns = new Map();
    this.decayRate = 0.96;
    this.cycleTimer = null;
    this.MAX_TRACES = 100;
    this.MAX_PATTERNS = 300;
    this.MAX_NOTES = 5;
    this.processing = false;
    this.destroyed = false;

    this.hydrate();
    this.startBackgroundLoop();
  }

  /* ============================================================
     1. SILENT OBSERVATION
  ============================================================ */

  observe(userInput, aiResponse) {
    if (this.destroyed || !userInput || !String(userInput).trim()) return;
    const cleanInput = String(userInput);
    const cleanResponse = String(aiResponse || "");

    const trace = {
      timestamp: this.nowProvider(),
      userInput: cleanInput.slice(0, 5000),
      aiResponse: cleanResponse.slice(0, 5000),
      detectedMood: this.inferLatentMood(cleanInput),
      topics: this.extractKeywords(cleanInput),
    };

    this.traces.push(trace);

    if (this.traces.length > this.MAX_TRACES) {
      this.traces.shift();
    }

    for (const topic of trace.topics) {
      this.reinforcePattern(topic, cleanInput);
    }
  }

  /* ============================================================
     2. SUBCONSCIOUS INTUITION
  ============================================================ */

  getPulse() {
    const now = this.nowProvider();

    const activePatterns = Array.from(this.patterns.values())
      .map((pattern) => this.getDecayedPattern(pattern, now))
      .filter((pattern) => pattern.weight >= 0.35)
      .sort((a, b) => b.weight - a.weight)
      .slice(0, 8);

    const recentTraces = this.traces.slice(-10);
    const moods = recentTraces.map((trace) => trace.detectedMood || "neutral");
    const dominantMood = this.mostFrequent(moods);

    const recentTopics = Array.from(
      new Set(recentTraces.flatMap((trace) => trace.topics))
    ).slice(0, 10);

    const proactiveHints = [];

    if (dominantMood === "frustrated" || dominantMood === "urgent") {
      proactiveHints.push(
        "Give direct, practical answers without unnecessary explanations."
      );
    }

    if (dominantMood === "curious") {
      proactiveHints.push(
        "Provide useful explanations and relevant connections."
      );
    }

    if (dominantMood === "happy") {
      proactiveHints.push(
        "Maintain a warm, natural conversational tone."
      );
    }

    if (activePatterns.length > 0) {
      proactiveHints.push(
        "Relevant recurring interests: " +
          activePatterns.map((p) => p.key).join(", ")
      );
    }

    if (recentTopics.length > 0) {
      proactiveHints.push(
        "Recent conversation context: " + recentTopics.join(", ")
      );
    }

    return {
      dominantMood,
      activePatterns,
      proactiveHints,
      recentTopics,
      confidence: Math.min(1, recentTraces.length / 10),
    };
  }

  /* ============================================================
     3. PATTERN REINFORCEMENT
  ============================================================ */

  reinforcePattern(key, snippet) {
    const normalizedKey = String(key || "").toLowerCase().trim();
    if (!normalizedKey) return;

    const now = this.nowProvider();
    const existing = this.patterns.get(normalizedKey);

    if (existing) {
      existing.weight = Math.min(1, existing.weight + 0.12);
      existing.lastReinforced = now;
      existing.occurrences += 1;

      if (existing.contextNotes.length < this.MAX_NOTES) {
        existing.contextNotes.push(String(snippet || "").slice(0, 120));
      }
    } else {
      if (this.patterns.size >= this.MAX_PATTERNS) {
        this.removeWeakestPattern();
      }

      this.patterns.set(normalizedKey, {
        id: this.createId(now),
        key: normalizedKey,
        weight: 0.25,
        lastReinforced: now,
        contextNotes: [String(snippet || "").slice(0, 120)],
        occurrences: 1,
      });
    }
  }

  /* ============================================================
     4. MEMORY DECAY
  ============================================================ */

  getDecayedPattern(pattern, now = this.nowProvider()) {
    const hoursElapsed = Math.max(0, (now - pattern.lastReinforced) / 3600000);
    const decay = Math.pow(this.decayRate, Math.min(hoursElapsed, 720));

    return {
      ...pattern,
      weight: pattern.weight * decay,
      contextNotes: [...(pattern.contextNotes || [])],
    };
  }

  /* ============================================================
     5. BACKGROUND CONSOLIDATION
  ============================================================ */

  consolidate() {
    if (this.destroyed || this.processing) return;
    this.processing = true;

    try {
      const now = this.nowProvider();

      for (const [key, pattern] of this.patterns) {
        const updated = this.getDecayedPattern(pattern, now);
        if (updated.weight < 0.1) {
          this.patterns.delete(key);
        } else {
          this.patterns.set(key, updated);
        }
      }

      this.persist();
    } catch (error) {
      console.error("[CELESTRA SUBCONSCIOUS] Consolidation error:", error);
    } finally {
      this.processing = false;
    }
  }

  /* ============================================================
     6. BACKGROUND DREAMING LOOP
  ============================================================ */

  startBackgroundLoop() {
    if (this.cycleTimer) {
      clearInterval(this.cycleTimer);
    }
    if (this.autoConsolidateMs <= 0) return;

    this.cycleTimer = setInterval(() => {
      if (!this.destroyed && !this.processing) {
        this.consolidate();
      }
    }, Math.max(5000, this.autoConsolidateMs));

    if (typeof this.cycleTimer?.unref === "function") {
      this.cycleTimer.unref();
    }
  }

  /* ============================================================
     7. MOOD DETECTION
  ============================================================ */

  inferLatentMood(text) {
    const lower = String(text || "").toLowerCase();

    if (/\b(now|fast|quick|hurry|abeg|sharp|asap)\b/.test(lower)) return "urgent";
    if (/\b(error|broken|not working|fail|wrong|again|fix)\b/.test(lower)) return "frustrated";
    if (/(haha|lol|😂|nice|love|awesome|mad o|lmao)/i.test(lower)) return "happy";
    if (/\b(why|how|explain|understand|learn|curious)\b/.test(lower)) return "curious";
    if (/\b(sad|tired|worried|difficult|confused)\b/.test(lower)) return "concerned";

    return "neutral";
  }

  /* ============================================================
     8. KEYWORD EXTRACTION
  ============================================================ */

  extractKeywords(text) {
    const stopWords = new Set([
      "the", "and", "for", "that", "this",
      "with", "you", "your", "are", "was",
      "have", "has", "had", "but", "not",
      "can", "will", "would", "could", "should",
      "what", "when", "where", "who", "why",
      "how", "then", "than", "from", "into",
      "about", "there", "their", "they", "them",
      "just", "some", "like", "want", "need",
      "please", "give", "make", "let", "its",
    ]);

    const words = String(text || "")
      .toLowerCase()
      .replace(/[^\p{L}\p{N}\s]/gu, " ")
      .split(/\s+/)
      .filter((word) => word.length >= 3 && !stopWords.has(word));

    const frequency = new Map();
    for (const word of words) {
      frequency.set(word, (frequency.get(word) || 0) + 1);
    }

    return Array.from(frequency.entries())
      .sort((a, b) => b[1] - a[1])
      .slice(0, 8)
      .map(([word]) => word);
  }

  /* ============================================================
     9. FREQUENCY ANALYSIS
  ============================================================ */

  mostFrequent(items) {
    if (!items.length) return "neutral";

    const counts = new Map();
    for (const item of items) {
      counts.set(item, (counts.get(item) || 0) + 1);
    }

    return Array.from(counts.entries()).sort((a, b) => b[1] - a[1])[0][0];
  }

  /* ============================================================
     10. ASSOCIATIVE MEMORY SEARCH
  ============================================================ */

  searchMemory(query) {
    const keywords = this.extractKeywords(query);
    if (!keywords.length) return [];

    return this.traces
      .map((trace) => ({
        trace,
        score: keywords.filter((keyword) => trace.topics.includes(keyword)).length,
      }))
      .filter((item) => item.score > 0)
      .sort((a, b) => b.score - a.score)
      .slice(0, 5)
      .map((item) => ({ ...item.trace, topics: [...item.trace.topics] }));
  }

  /* ============================================================
     11. MEMORY EXPORT
  ============================================================ */

  exportMemory() {
    return {
      version: 2,
      traces: this.traces.map((trace) => ({ ...trace, topics: [...trace.topics] })),
      patterns: Array.from(this.patterns.values()).map((pattern) => ({
        ...pattern,
        contextNotes: [...(pattern.contextNotes || [])],
      })),
      lastConsolidated: this.nowProvider(),
    };
  }

  /* ============================================================
     12. MEMORY IMPORT
  ============================================================ */

  importMemory(data) {
    try {
      if (
        !data ||
        data.version !== 2 ||
        !Array.isArray(data.traces) ||
        !Array.isArray(data.patterns)
      ) {
        return false;
      }

      this.traces = data.traces
        .filter((trace) => typeof trace.userInput === "string" && Array.isArray(trace.topics))
        .slice(-this.MAX_TRACES);

      this.patterns.clear();
      for (const pattern of data.patterns) {
        if (
          typeof pattern.key === "string" &&
          typeof pattern.weight === "number" &&
          pattern.weight >= 0 &&
          pattern.weight <= 1
        ) {
          this.patterns.set(pattern.key, {
            ...pattern,
            contextNotes: Array.isArray(pattern.contextNotes) ? [...pattern.contextNotes] : [],
          });
        }
      }

      this.persist();
      return true;
    } catch {
      return false;
    }
  }

  /* ============================================================
     13. PERSISTENCE
  ============================================================ */

  getStore() {
    if (this.storage) return this.storage;
    if (typeof globalThis.localStorage !== "undefined") return globalThis.localStorage;
    return null;
  }

  persist() {
    try {
      const store = this.getStore();
      if (!store) return;
      store.setItem(this.storageKey, JSON.stringify(this.exportMemory()));
    } catch (error) {
      console.warn("[CELESTRA] Memory persistence unavailable:", error);
    }
  }

  hydrate() {
    try {
      const store = this.getStore();
      if (!store) return;
      const saved = store.getItem(this.storageKey);
      if (saved) {
        this.importMemory(JSON.parse(saved));
      }
    } catch (error) {
      console.warn("[CELESTRA] Memory restoration failed:", error);
    }
  }

  /* ============================================================
     14. MEMORY MANAGEMENT
  ============================================================ */

  getRecentTraces() {
    return this.traces.slice(-20).map((trace) => ({
      ...trace,
      topics: [...trace.topics],
    }));
  }

  getPatternCount() {
    return this.patterns.size;
  }

  clearMemory() {
    this.traces = [];
    this.patterns.clear();

    try {
      const store = this.getStore();
      if (store) {
        store.removeItem(this.storageKey);
      }
    } catch (error) {
      console.error("[CELESTRA] Memory clear failed:", error);
    }
  }

  removeWeakestPattern() {
    const weakest = Array.from(this.patterns.entries()).sort(
      (a, b) => a[1].weight - b[1].weight
    )[0];

    if (weakest) {
      this.patterns.delete(weakest[0]);
    }
  }

  createId(now = this.nowProvider()) {
    return `pat_${now}_${Math.random().toString(36).slice(2, 8)}`;
  }

  /* ============================================================
     15. SHUTDOWN
  ============================================================ */

  destroy() {
    this.destroyed = true;
    if (this.cycleTimer) {
      clearInterval(this.cycleTimer);
      this.cycleTimer = null;
    }
    this.persist();
  }
}

/* ============================================================
   16. GLOBAL SUBCONSCIOUS INSTANCE
============================================================ */

export const CelestraSubconscious = new SubconsciousCore(15000);

/* ============================================================
   17. PRE-RESPONSE AI INTEGRATION
============================================================ */

export function getCelestraIntuition(core = CelestraSubconscious) {
  const pulse = core.getPulse();

  return [
    "CELESTRA SUBCONSCIOUS CONTEXT:",
    `Dominant conversational tone: ${pulse.dominantMood}`,
    `Context confidence: ${pulse.confidence}`,
    `Relevant topics: ${pulse.recentTopics.join(", ")}`,
    ...pulse.proactiveHints,
    "",
    "Use relevant context naturally.",
    "Never invent memories.",
    "Do not assume inferred moods are facts.",
    "Do not expose internal memory tracking.",
    "Current user instructions always take priority.",
  ].join("\n");
}

/* ============================================================
   18. POST-RESPONSE AI INTEGRATION
============================================================ */

export function observeCelestraInteraction(
  userInput,
  aiResponse,
  core = CelestraSubconscious
) {
  core.observe(userInput, aiResponse);
}

/* ============================================================
   19. UNIFIED CHAT PIPELINE
============================================================ */

export async function runCelestraChat(options) {
  const {
    systemPrompt,
    userMessage,
    generateResponse,
    core = CelestraSubconscious,
  } = options;

  const subconsciousContext = getCelestraIntuition(core);
  const enhancedSystemPrompt = `${systemPrompt}\n\n${subconsciousContext}`.trim();

  const aiResponse = await generateResponse(enhancedSystemPrompt, userMessage);
  observeCelestraInteraction(userMessage, aiResponse, core);
  return aiResponse;
}
