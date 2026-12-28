/**
 * Zero-cost smart response cache (In-Memory TTL + Vercel Edge CDN headers).
 * - Only caches anonymous/public GET requests (never caches authenticated or include_hidden queries).
 * - Automatically invalidates namespace cache on any successful mutating request (POST/PUT/PATCH/DELETE).
 * - Adds X-Cache: HIT | MISS | BYPASS header for transparent verification.
 */

const cacheStore = new Map(); // namespace -> Map<key, { body, expiresAt }>

function getNamespaceMap(namespace) {
  let map = cacheStore.get(namespace);
  if (!map) {
    map = new Map();
    cacheStore.set(namespace, map);
  }
  return map;
}

export function invalidateCache(namespace) {
  if (!namespace) {
    cacheStore.clear();
    return;
  }
  cacheStore.delete(namespace);
}

/**
 * Express middleware factory for caching public GET endpoints inside a route prefix.
 *
 * @param {string} namespace - e.g. 'clinics', 'doctors', 'offers'
 * @param {object} options
 * @param {number} [options.ttlSeconds=60] - In-memory & Edge s-maxage TTL
 * @param {number} [options.swrSeconds=300] - stale-while-revalidate window for Edge CDN
 */
export function smartCache(namespace, { ttlSeconds = 60, swrSeconds = 300 } = {}) {
  const ttlMs = ttlSeconds * 1000;

  return (req, res, next) => {
    const method = (req.method || 'GET').toUpperCase();

    // Auto-invalidate namespace after any successful write request
    if (method !== 'GET' && method !== 'HEAD' && method !== 'OPTIONS') {
      res.on('finish', () => {
        if (res.statusCode >= 200 && res.statusCode < 400) {
          invalidateCache(namespace);
        }
      });
      res.setHeader('X-Cache', 'BYPASS');
      return next();
    }

    // Never cache authenticated requests or admin include_hidden queries
    if (
      req.headers.authorization ||
      req.query?.include_hidden === 'true' ||
      req.query?.include_hidden === '1'
    ) {
      res.setHeader('X-Cache', 'BYPASS');
      res.setHeader('Cache-Control', 'private, no-store');
      return next();
    }

    const key = req.originalUrl || req.url;
    const nsMap = getNamespaceMap(namespace);
    const now = Date.now();
    const cached = nsMap.get(key);

    if (cached && cached.expiresAt > now) {
      res.setHeader('X-Cache', 'HIT');
      res.setHeader('Cache-Control', `public, s-maxage=${ttlSeconds}, stale-while-revalidate=${swrSeconds}`);
      return res.status(200).json(cached.body);
    }

    // Intercept res.json to store successful 200 responses
    const originalJson = res.json.bind(res);
    res.json = (body) => {
      if (res.statusCode === 200 && body && body.success !== false) {
        // Bound map size per namespace to avoid unbounded memory growth
        if (nsMap.size >= 150) {
          const oldestKey = nsMap.keys().next().value;
          if (oldestKey !== undefined) nsMap.delete(oldestKey);
        }
        nsMap.set(key, { body, expiresAt: Date.now() + ttlMs });
        res.setHeader('X-Cache', 'MISS');
        res.setHeader('Cache-Control', `public, s-maxage=${ttlSeconds}, stale-while-revalidate=${swrSeconds}`);
      } else {
        res.setHeader('X-Cache', 'BYPASS');
      }
      return originalJson(body);
    };

    return next();
  };
}
