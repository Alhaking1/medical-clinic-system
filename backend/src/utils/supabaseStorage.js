/**
 * Supabase Storage uploader (zero extra dependencies — uses native fetch).
 * Automatically activates when SUPABASE_URL + SUPABASE_SERVICE_ROLE_KEY are set.
 * Falls back cleanly to null when unconfigured so local dev continues using disk.
 */

const DEFAULT_SUPABASE_URL = 'https://bwtwqjsbjwokdimihnke.supabase.co';
const DEFAULT_BUCKET = 'tabeebak-uploads';

export function isSupabaseStorageEnabled() {
  return Boolean(process.env.SUPABASE_SERVICE_ROLE_KEY);
}

/**
 * Upload a Buffer directly to Supabase Storage public bucket.
 *
 * @param {Buffer} buffer - File contents
 * @param {string} objectPath - e.g. "avatars/avatar_123.webp"
 * @param {string} contentType - e.g. "image/webp" or "image/jpeg" or "application/pdf"
 * @returns {Promise<string|null>} Public CDN URL if uploaded, or null if not configured
 */
export async function uploadToSupabaseStorage(buffer, objectPath, contentType = 'application/octet-stream') {
  const serviceKey = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!serviceKey) return null;

  const supabaseUrl = (process.env.SUPABASE_URL || DEFAULT_SUPABASE_URL).replace(/\/+$/, '');
  const bucket = process.env.SUPABASE_STORAGE_BUCKET || DEFAULT_BUCKET;
  const cleanPath = String(objectPath || '').replace(/^\/+/, '');

  const uploadUrl = `${supabaseUrl}/storage/v1/object/${bucket}/${cleanPath}`;
  const res = await fetch(uploadUrl, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${serviceKey}`,
      apikey: serviceKey,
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

  return `${supabaseUrl}/storage/v1/object/public/${bucket}/${cleanPath}`;
}
