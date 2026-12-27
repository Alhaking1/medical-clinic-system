import crypto from 'crypto';
import db from '../config/database.js';

export const ADMIN_DEVICE_COOKIE = 'tb_admin_dev';
const CACHE_TTL_MS = 60 * 1000;
const deviceCache = new Map(); // id -> { hash, active, expiresAt }

let tableReadyPromise = null;

async function ensureTable() {
  if (!tableReadyPromise) {
    tableReadyPromise = (async () => {
      try {
        await db.exec(`
          CREATE TABLE IF NOT EXISTS admin_trusted_devices (
            id SERIAL PRIMARY KEY,
            device_label TEXT,
            token_hash TEXT NOT NULL,
            user_agent TEXT,
            ip_address TEXT,
            is_active INTEGER DEFAULT 1,
            created_at TEXT DEFAULT CURRENT_TIMESTAMP,
            last_seen_at TEXT DEFAULT CURRENT_TIMESTAMP
          )
        `);
      } catch (err) {
        tableReadyPromise = null;
        throw err;
      }
    })();
  }
  return tableReadyPromise;
}

function hashToken(token) {
  return crypto.createHash('sha256').update(String(token)).digest('hex');
}

function safeEqual(a, b) {
  const bufA = Buffer.from(String(a || ''), 'utf8');
  const bufB = Buffer.from(String(b || ''), 'utf8');
  if (bufA.length !== bufB.length || bufA.length === 0) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

function parseCookies(cookieHeader) {
  const out = {};
  if (!cookieHeader) return out;
  for (const part of String(cookieHeader).split(';')) {
    const idx = part.indexOf('=');
    if (idx <= 0) continue;
    const key = part.slice(0, idx).trim();
    const val = part.slice(idx + 1).trim();
    try {
      out[key] = decodeURIComponent(val);
    } catch {
      out[key] = val;
    }
  }
  return out;
}

export function sendStealth404(req, res) {
  res.setHeader('Cache-Control', 'no-store, no-cache, must-revalidate, private');
  res.setHeader('X-Robots-Tag', 'noindex, nofollow, noarchive');
  if (req.originalUrl && req.originalUrl.startsWith('/api/')) {
    return res.status(404).json({ error: 'Not Found' });
  }
  return res
    .status(404)
    .type('html')
    .send('<!DOCTYPE html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>404 Not Found</title><style>body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;font-family:system-ui,-apple-system,sans-serif;background:#fff;color:#111}div{text-align:center}h1{font-size:28px;font-weight:600;margin:0 0 6px}p{font-size:14px;color:#666;margin:0}</style></head><body><div><h1>404</h1><p>Not Found</p></div></body></html>');
}

function getClientIp(req) {
  const fwd = req.headers['x-forwarded-for'];
  if (typeof fwd === 'string' && fwd.length > 0) {
    return fwd.split(',')[0].trim();
  }
  return req.socket?.remoteAddress || '';
}

export async function isTrustedAdminDevice(req) {
  const configuredKey = process.env.ADMIN_DEVICE_KEY;
  if (!configuredKey) {
    // Fail-closed in production; fail-open only if explicitly local dev without key
    return process.env.NODE_ENV !== 'production' && !process.env.VERCEL;
  }

  const cookies = parseCookies(req.headers?.cookie);
  const raw = cookies[ADMIN_DEVICE_COOKIE];
  if (!raw || !raw.includes('.')) return false;

  const dotIdx = raw.indexOf('.');
  const id = parseInt(raw.slice(0, dotIdx), 10);
  const token = raw.slice(dotIdx + 1);
  if (!Number.isFinite(id) || id <= 0 || token.length < 32) return false;

  const incomingHash = hashToken(token);
  const now = Date.now();
  const cached = deviceCache.get(id);
  if (cached && cached.expiresAt > now) {
    return Boolean(cached.active && safeEqual(cached.hash, incomingHash));
  }

  try {
    await ensureTable();
    const row = await db
      .prepare('SELECT id, token_hash, is_active FROM admin_trusted_devices WHERE id = ?')
      .get(id);

    if (!row) {
      deviceCache.set(id, { hash: '', active: false, expiresAt: now + CACHE_TTL_MS });
      return false;
    }

    const active = Number(row.is_active) === 1;
    deviceCache.set(id, {
      hash: row.token_hash,
      active,
      expiresAt: now + CACHE_TTL_MS,
    });

    const ok = active && safeEqual(row.token_hash, incomingHash);
    if (ok) {
      // Best-effort last_seen update (non-blocking)
      db.prepare('UPDATE admin_trusted_devices SET last_seen_at = ? WHERE id = ?')
        .run(new Date().toISOString(), id)
        .catch(() => {});
    }
    return ok;
  } catch (err) {
    console.error('[adminDeviceLock] verify error:', err.message);
    return false;
  }
}

export async function requireTrustedAdminDevice(req, res, next) {
  try {
    const ok = await isTrustedAdminDevice(req);
    if (!ok) return sendStealth404(req, res);
    return next();
  } catch {
    return sendStealth404(req, res);
  }
}

export async function handleAdminDevicePair(req, res) {
  const configuredKey = process.env.ADMIN_DEVICE_KEY;
  const providedKey = String(req.query?.key || '');

  if (!configuredKey || !safeEqual(providedKey, configuredKey)) {
    return sendStealth404(req, res);
  }

  try {
    await ensureTable();
    const rawToken = crypto.randomBytes(32).toString('hex');
    const tokenHash = hashToken(rawToken);
    const label = String(req.query?.name || '').trim().slice(0, 80) || 'Authorized Device';
    const userAgent = String(req.headers['user-agent'] || '').slice(0, 240);
    const ipAddress = getClientIp(req).slice(0, 64);
    const nowIso = new Date().toISOString();

    const result = await db
      .prepare(
        `INSERT INTO admin_trusted_devices (device_label, token_hash, user_agent, ip_address, is_active, created_at, last_seen_at)
         VALUES (?, ?, ?, ?, 1, ?, ?)`
      )
      .run(label, tokenHash, userAgent, ipAddress, nowIso, nowIso);

    const deviceId = result?.lastInsertRowid;
    if (!deviceId) {
      return sendStealth404(req, res);
    }

    deviceCache.set(Number(deviceId), {
      hash: tokenHash,
      active: true,
      expiresAt: Date.now() + CACHE_TTL_MS,
    });

    const cookieVal = encodeURIComponent(`${deviceId}.${rawToken}`);
    const isSecure = Boolean(process.env.VERCEL || process.env.NODE_ENV === 'production' || req.secure);
    const cookieParts = [
      `${ADMIN_DEVICE_COOKIE}=${cookieVal}`,
      'Path=/',
      'HttpOnly',
      'SameSite=Lax',
      'Max-Age=315360000', // 10 years
    ];
    if (isSecure) cookieParts.push('Secure');

    res.setHeader('Set-Cookie', cookieParts.join('; '));
    res.setHeader('Cache-Control', 'no-store, private');
    return res.redirect(302, '/admin/login');
  } catch (err) {
    console.error('[adminDeviceLock] pair error:', err.message);
    return sendStealth404(req, res);
  }
}

export function getCurrentDeviceId(req) {
  const cookies = parseCookies(req.headers?.cookie);
  const raw = cookies[ADMIN_DEVICE_COOKIE];
  if (!raw || !raw.includes('.')) return null;
  const id = parseInt(raw.slice(0, raw.indexOf('.')), 10);
  return Number.isFinite(id) && id > 0 ? id : null;
}

export function invalidateDeviceCache(id) {
  const numId = parseInt(id, 10);
  if (Number.isFinite(numId)) deviceCache.delete(numId);
}

export async function handleListAdminDevices(req, res) {
  try {
    await ensureTable();
    const currentId = getCurrentDeviceId(req);
    const rows = await db
      .prepare(
        `SELECT id, device_label, user_agent, ip_address, is_active, created_at, last_seen_at
         FROM admin_trusted_devices
         ORDER BY last_seen_at DESC, id DESC`
      )
      .all();
    const devices = (rows || []).map((r) => ({
      ...r,
      is_active: Number(r.is_active) === 1,
      is_current: currentId !== null && Number(r.id) === currentId,
    }));
    return res.json({ success: true, current_device_id: currentId, devices });
  } catch (err) {
    console.error('[adminDeviceLock] list error:', err.message);
    return res.status(500).json({ success: false, message: 'تعذر جلب قائمة الأجهزة' });
  }
}

export async function handleToggleAdminDevice(req, res) {
  try {
    await ensureTable();
    const targetId = parseInt(req.params.id, 10);
    if (!Number.isFinite(targetId) || targetId <= 0) {
      return res.status(400).json({ success: false, message: 'معرّف غير صالح' });
    }
    const row = await db
      .prepare('SELECT id, is_active FROM admin_trusted_devices WHERE id = ?')
      .get(targetId);
    if (!row) {
      return res.status(404).json({ success: false, message: 'الجهاز غير موجود' });
    }
    const nextActive = Number(row.is_active) === 1 ? 0 : 1;
    await db
      .prepare('UPDATE admin_trusted_devices SET is_active = ? WHERE id = ?')
      .run(nextActive, targetId);
    invalidateDeviceCache(targetId);
    return res.json({
      success: true,
      id: targetId,
      is_active: nextActive === 1,
      message: nextActive === 1 ? 'تم تفعيل الجهاز' : 'تم تعطيل الجهاز',
    });
  } catch (err) {
    console.error('[adminDeviceLock] toggle error:', err.message);
    return res.status(500).json({ success: false, message: 'تعذر تحديث حالة الجهاز' });
  }
}

export async function handleUpdateSelfDeviceInfo(req, res) {
  try {
    await ensureTable();
    const currentId = getCurrentDeviceId(req);
    if (!currentId) {
      return res.status(400).json({ success: false, message: 'لا يوجد جهاز حالي' });
    }
    const model = String(req.body?.model || '').trim().slice(0, 80);
    const platform = String(req.body?.platform || '').trim().slice(0, 40);
    const platformVersion = String(req.body?.platformVersion || '').trim().slice(0, 24);
    if (!model && !platform) {
      return res.json({ success: true, updated: false });
    }
    const readable = [
      model || platform,
      model && platform ? `${platform}${platformVersion ? ' ' + platformVersion : ''}` : platformVersion,
    ].filter(Boolean).join(' · ').slice(0, 80);

    // Only replace auto/generic labels; keep custom user-chosen names intact
    const row = await db
      .prepare('SELECT device_label FROM admin_trusted_devices WHERE id = ?')
      .get(currentId);
    const existing = String(row?.device_label || '');
    const isGeneric =
      !existing ||
      existing === 'Authorized Device' ||
      existing === 'MyPhone' ||
      /^هاتف Android/.test(existing) ||
      /^كمبيوتر Windows/.test(existing) ||
      /^جهاز Linux/.test(existing);

    if (isGeneric && readable) {
      await db
        .prepare('UPDATE admin_trusted_devices SET device_label = ? WHERE id = ?')
        .run(readable, currentId);
      return res.json({ success: true, updated: true, device_label: readable });
    }
    return res.json({ success: true, updated: false, device_label: existing });
  } catch (err) {
    console.error('[adminDeviceLock] self-info error:', err.message);
    return res.status(500).json({ success: false, message: 'تعذر تحديث معلومات الجهاز' });
  }
}

export async function handleRenameAdminDevice(req, res) {
  try {
    await ensureTable();
    const targetId = parseInt(req.params.id, 10);
    const label = String(req.body?.device_label || '').trim().slice(0, 80);
    if (!Number.isFinite(targetId) || targetId <= 0 || !label) {
      return res.status(400).json({ success: false, message: 'الاسم أو المعرّف غير صالح' });
    }
    const info = await db
      .prepare('UPDATE admin_trusted_devices SET device_label = ? WHERE id = ?')
      .run(label, targetId);
    if (!info || info.changes === 0) {
      return res.status(404).json({ success: false, message: 'الجهاز غير موجود' });
    }
    return res.json({ success: true, id: targetId, device_label: label, message: 'تم حفظ الاسم' });
  } catch (err) {
    console.error('[adminDeviceLock] rename error:', err.message);
    return res.status(500).json({ success: false, message: 'تعذر تحديث اسم الجهاز' });
  }
}

export async function handleDeleteAdminDevice(req, res) {
  try {
    await ensureTable();
    const targetId = parseInt(req.params.id, 10);
    if (!Number.isFinite(targetId) || targetId <= 0) {
      return res.status(400).json({ success: false, message: 'معرّف غير صالح' });
    }
    const info = await db
      .prepare('DELETE FROM admin_trusted_devices WHERE id = ?')
      .run(targetId);
    invalidateDeviceCache(targetId);
    if (!info || info.changes === 0) {
      return res.status(404).json({ success: false, message: 'الجهاز غير موجود' });
    }
    return res.json({ success: true, id: targetId, message: 'تم حذف الجهاز' });
  } catch (err) {
    console.error('[adminDeviceLock] delete error:', err.message);
    return res.status(500).json({ success: false, message: 'تعذر حذف الجهاز' });
  }
}
