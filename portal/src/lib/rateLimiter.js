'use strict';

/**
 * Sliding-window rate limiter: at most `max` events per `windowMs`.
 * Stores only the timestamps of accepted events, so it never grows past `max`.
 * Inject `now` in tests to avoid sleeping.
 */
class RateLimiter {
  constructor(max, windowMs) {
    this.max = max;
    this.windowMs = windowMs;
    this.hits = [];
  }

  /** Drops events older than the window and returns how many remain. */
  prune(now = Date.now()) {
    this.hits = this.hits.filter(at => now - at < this.windowMs);
    return this.hits.length;
  }

  /** Records one event; false when the caller is over the limit. */
  allow(now = Date.now()) {
    if (this.prune(now) >= this.max) {
      return false;
    }
    this.hits.push(now);
    return true;
  }
}

/**
 * The same window kept per key (one per client IP, one per chat socket).
 * Keys are evicted once their window is empty so the map stays bounded.
 */
class KeyedRateLimiter {
  constructor(max, windowMs, maxKeys = 2000) {
    this.max = max;
    this.windowMs = windowMs;
    this.maxKeys = maxKeys;
    this.entries = new Map();
  }

  allow(key, now = Date.now()) {
    let limiter = this.entries.get(key);
    if (!limiter) {
      if (this.entries.size >= this.maxKeys) {
        this.evict(now);
      }
      limiter = new RateLimiter(this.max, this.windowMs);
      this.entries.set(key, limiter);
    }
    return limiter.allow(now);
  }

  evict(now) {
    for (const [key, limiter] of this.entries) {
      if (limiter.prune(now) === 0) {
        this.entries.delete(key);
      }
    }
    // Still full of live keys: drop the oldest half (Map keeps insertion order).
    let excess = this.entries.size - Math.floor(this.maxKeys / 2);
    for (const key of this.entries.keys()) {
      if (excess-- <= 0) {
        break;
      }
      this.entries.delete(key);
    }
  }
}

module.exports = { RateLimiter, KeyedRateLimiter };
