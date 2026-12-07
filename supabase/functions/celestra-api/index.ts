import { serve } from "https://deno.land/std/http/server.ts";

const API_URL = "https://openrouter.ai/api/v1/chat/completions";

const API_KEY = Deno.env.get("OPENROUTER_API_KEY") || "";
const SYNTHESIS_MODEL = Deno.env.get("CELESTRA_SYNTHESIS_MODEL") || "";
const MODELS = (Deno.env.get("CELESTRA_MODELS") || "")
  .split(",")
  .map((x) => x.trim())
  .filter(Boolean)
  .slice(0, 20);

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

interface ModelResult {
  model: string;
  answer: string;
  success: boolean;
  error?: string;
}

async function askModel(
  model: string,
  question: string,
  timeoutMs: number
): Promise<ModelResult> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);

  try {
    const response = await fetch(API_URL, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${API_KEY}`,
        "Content-Type": "application/json",
        "X-Title": "CELESTRA AI",
      },
      signal: controller.signal,
      body: JSON.stringify({
        model,
        messages: [
          {
            role: "system",
            content:
              "You are an advanced AI assistant for a student in Nigeria. " +
              "Answer directly and accurately FIRST without unrequested history, origin, or movie tangents. " +
              "For any calculation, show 2 to 3 different solving methods and confirm the same final answer with units. " +
              "Explain uncertainty and never invent facts.",
          },
          {
            role: "user",
            content: question,
          },
        ],
        temperature: 0.3,
        max_tokens: 700,
      }),
    });

    if (!response.ok) {
      throw new Error(`HTTP ${response.status}`);
    }

    const data = await response.json();
    const answer = data.choices?.[0]?.message?.content;

    if (!answer) {
      throw new Error("Empty AI response");
    }

    return {
      model,
      answer,
      success: true,
    };
  } catch (error) {
    return {
      model,
      answer: "",
      success: false,
      error: String(error),
    };
  } finally {
    clearTimeout(timer);
  }
}

async function synthesize(
  question: string,
  answers: Array<{ model: string; answer: string }>,
  timeoutMs: number
): Promise<string | null> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);

  try {
    const evidence = answers
      .map((item, index) => `RESPONSE ${index + 1}:\n${item.answer}`)
      .join("\n\n");

    const response = await fetch(API_URL, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${API_KEY}`,
        "Content-Type": "application/json",
        "X-Title": "CELESTRA AI",
      },
      signal: controller.signal,
      body: JSON.stringify({
        model: SYNTHESIS_MODEL,
        messages: [
          {
            role: "system",
            content: `
You are CELESTRA, an independent advanced AI assistant.

Analyze all supplied AI responses.

YOUR OBJECTIVES:
1. Understand the user's question.
2. Compare the different answers.
3. Identify agreements and disagreements.
4. Detect unsupported claims.
5. Prioritize factual accuracy.
6. Combine the strongest information.
7. Remove unnecessary repetition.
8. Explain complicated subjects simply.
9. Communicate naturally.
10. Deliver a complete, direct answer first.

RULES:
Never assume majority opinion is automatically correct.
Never invent facts.
Explain uncertainty.
Do not reveal internal processing.
Do not mention AI provider names.
For calculations, preserve full step-by-step solving across 2 to 3 methods.

Produce ONE final answer as CELESTRA.
`,
          },
          {
            role: "user",
            content: `
USER QUESTION:
${question}

RESPONSES FROM OTHER AI MODELS:
${evidence}

Generate CELESTRA'S final answer.
`,
          },
        ],
        temperature: 0.2,
        max_tokens: 1000,
      }),
    });

    if (!response.ok) {
      throw new Error("Synthesis failed");
    }

    const data = await response.json();
    return data.choices?.[0]?.message?.content || null;
  } finally {
    clearTimeout(timer);
  }
}

serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  if (req.method !== "POST") {
    return Response.json(
      { error: "POST required" },
      { status: 405, headers: corsHeaders }
    );
  }

  try {
    if (!API_KEY || !SYNTHESIS_MODEL) {
      throw new Error("Missing API configuration");
    }

    if (MODELS.length === 0) {
      throw new Error("No models configured");
    }

    const { question } = await req.json();

    if (
      typeof question !== "string" ||
      !question.trim() ||
      question.length > 12000
    ) {
      return Response.json(
        { error: "Enter a valid question." },
        { status: 400, headers: corsHeaders }
      );
    }

    const started = Date.now();

    const results = await Promise.all(
      MODELS.map((model) => askModel(model, question.trim(), 4300))
    );

    const successful = results.filter((item) => item.success);

    if (successful.length === 0) {
      throw new Error("No AI models responded");
    }

    const elapsed = Date.now() - started;
    const remaining = 6800 - elapsed;

    let finalAnswer: string | null = null;
    let synthesisCompleted = false;

    if (remaining > 300) {
      try {
        finalAnswer = await synthesize(
          question,
          successful,
          Math.min(remaining - 100, 2200)
        );
        synthesisCompleted = Boolean(finalAnswer);
      } catch (error) {
        console.error("Synthesis error:", String(error));
      }
    }

    if (!finalAnswer) {
      finalAnswer = successful.sort(
        (a, b) => b.answer.length - a.answer.length
      )[0].answer;
    }

    return Response.json(
      {
        success: true,
        assistant: "CELESTRA",
        answer: finalAnswer,
        models_configured: MODELS.length,
        models_answered: successful.length,
        processing_time_ms: Date.now() - started,
        synthesis_completed: synthesisCompleted,
        engine: "CELESTRA PARALLEL INTELLIGENCE",
      },
      { headers: corsHeaders }
    );
  } catch (error) {
    console.error("CELESTRA ERROR:", error);

    return Response.json(
      {
        success: false,
        assistant: "CELESTRA",
        error: "CELESTRA could not complete the request.",
      },
      { status: 500, headers: corsHeaders }
    );
  }
});
