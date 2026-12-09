'use strict';

/**
 * Security headers for the public site.
 *
 * The portal is one origin serving its own static files, so the policy can be
 * strict without needing a CDN: inline styles are allowed because the page
 * sets a few style attributes, but no third-party script may run. Adding an
 * external script tag later means loosening `script-src`.
 */
function securityHeaders() {
  const csp = [
    "default-src 'self'",
    "script-src 'self'",
    "style-src 'self' 'unsafe-inline' https://cdnjs.cloudflare.com https://fonts.googleapis.com",
    "font-src 'self' https://cdnjs.cloudflare.com https://fonts.gstatic.com data:",
    "img-src 'self' data: https:",
    "connect-src 'self'",
    "frame-src https://maps.google.com https://www.google.com",
    "frame-ancestors 'none'",
    "base-uri 'self'",
    "form-action 'self'"
  ].join('; ');

  return function headers(req, res, next) {
    res.setHeader('Content-Security-Policy', csp);
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('X-Frame-Options', 'DENY');
    res.setHeader('Referrer-Policy', 'strict-origin-when-cross-origin');
    res.setHeader('Permissions-Policy', 'camera=(), microphone=(), geolocation=()');
    res.setHeader('Cross-Origin-Opener-Policy', 'same-origin');
    if (req.secure || req.headers['x-forwarded-proto'] === 'https') {
      res.setHeader('Strict-Transport-Security', 'max-age=31536000; includeSubDomains');
    }
    next();
  };
}

/**
 * Allowed browser origins for cross-origin API calls. The site and its API are
 * same-origin, so the default is "no cross-origin". Set ALLOWED_ORIGINS (comma
 * separated) only if another site genuinely needs to call the API.
 */
function allowedOrigins() {
  return String(process.env.ALLOWED_ORIGINS || '')
    .split(',')
    .map((origin) => origin.trim())
    .filter(Boolean);
}

function originAllowed(origin) {
  if (!origin) {
    return true; // curl, same-origin form posts, server-to-server
  }
  const allowlist = allowedOrigins();
  return allowlist.includes(origin);
}

module.exports = { securityHeaders, allowedOrigins, originAllowed };
