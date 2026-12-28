/**
 * Supabase Storage uploader/downloader (zero extra dependencies — uses native fetch).
 * - Public assets (avatars, clinics, offers) -> bucket `tabeebak-uploads` (public CDN).
 * - Private medical chat attachments -> bucket `tabeebak-private-chat` (public=false, served ONLY via auth-checked backend proxy).
 */

const DEFAULT_SUPABASE_URL = 'https://bwtwqjsbjwokdimihnke.supabase.co';
const PUBLIC_BUCKET = process.env.SUPABASE_STORAGE_BUCKET || 'tabeebak-uploads';
const PRIVATE_CHAT_BUCKET = process.env.SUPABASE_PRIVATE_CHAT_BUCKET || 'tabeebak-private-chat';

export function isSupabaseStorageEnabled() {
  return Boolean(process.env.SUPABASE_SERVICE_ROLE_KEY);
}

function getBaseConfig() {
  const serviceKey = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!serviceKey) return null;
  const supabaseUrl = (process.env.SUPABASE_URL || DEFAULT_SUPABASE_URL).replace(/\/+$/, '');
  return { serviceKey, supabaseUrl };
}

/**
 * Upload a Buffer to the PUBLIC bucket and return its permanent CDN URL.
 */
export async function uploadToSupabaseStorage(buffer, objectPath, contentType = 'application/octet-stream') {
  const cfg = getBaseConfig();
  if (!cfg) return null;

  const cleanPath = String(objectPath || '').replace(/^\/+/, '');
  const uploadUrl = `${cfg.supabaseUrl}/storage/v1/object/${PUBLIC_BUCKET}/${cleanPath}`;
  const res = await fetch(uploadUrl, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${cfg.serviceKey}`,
      apikey: cfg.serviceKey,
      'Content-Type': contentType,
      'x-upsert': 'true',
      'Cache-Control': 'public, max-age=31536000, immutable',
    },
    body: buffer,
  });

  if (!res.ok) {
    const errText = await res.text().catch(() => '');
    throw new Error(`Supabase Storage upload failed (${res.status}): ${errText.slice(0, 200)}`);
  }

  return `${cfg.supabaseUrl}/storage/v1/object/public/${PUBLIC_BUCKET}/${cleanPath}`;
}

/**
 * Upload a Buffer to the PRIVATE chat bucket (NOT publicly readable).
 */
export async function uploadPrivateChatAttachment(buffer, filename, contentType = 'application/octet-stream') {
  const cfg = getBaseConfig();
  if (!cfg) return false;

  const cleanName = String(filename || '').replace(/[^a-zA-Z0-9._-]/g, '');
  const uploadUrl = `${cfg.supabaseUrl}/storage/v1/object/${PRIVATE_CHAT_BUCKET}/${cleanName}`;
  const res = await fetch(uploadUrl, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${cfg.serviceKey}`,
      apikey: cfg.serviceKey,
      'Content-Type': contentType,
      'x-upsert': 'true',
      'Cache-Control': 'private, no-store',
    },
    body: buffer,
  });

  if (!res.ok) {
    const errText = await res.text().catch(() => '');
    throw new Error(`Private chat upload failed (${res.status}): ${errText.slice(0, 200)}`);
  }

  return true;
}

/**
 * Download a file from the PRIVATE chat bucket (backend-only after verifying conversation ownership).
 */
export async function downloadPrivateChatAttachment(filename) {
  const cfg = getBaseConfig();
  if (!cfg) return null;

  const cleanName = String(filename || '').replace(/[^a-zA-Z0-9._-]/g, '');
  const url = `${cfg.supabaseUrl}/storage/v1/object/authenticated/${PRIVATE_CHAT_BUCKET}/${cleanName}`;
  const res = await fetch(url, {
    method: 'GET',
    headers: {
      Authorization: `Bearer ${cfg.serviceKey}`,
      apikey: cfg.serviceKey,
    },
  });

  if (!res.ok) return null;
  const arr = await res.arrayBuffer();
  return {
    buffer: Buffer.from(arr),
    contentType: res.headers.get('content-type') || 'application/octet-stream',
  };
}
