export class SlidingWindowRateLimiter {
  constructor({ maxRequests = 30, windowMs = 60_000 } = {}) {
    this.maxRequests = maxRequests;
    this.windowMs = windowMs;
    this.buckets = new Map();
  }

  checkAndRecord(key, now = Date.now()) {
    const cleanKey = String(key || "anonymous");
    const cutoff = now - this.windowMs;
    const prev = this.buckets.get(cleanKey) || [];
    const active = prev.filter((ts) => ts > cutoff);
    if (active.length >= this.maxRequests) {
      this.buckets.set(cleanKey, active);
      return {
        allowed: false,
        remaining: 0,
        retryAfterMs: Math.max(1000, active[0] + this.windowMs - now),
      };
    }
    active.push(now);
    this.buckets.set(cleanKey, active);
    return {
      allowed: true,
      remaining: Math.max(0, this.maxRequests - active.length),
      retryAfterMs: 0,
    };
  }
}
