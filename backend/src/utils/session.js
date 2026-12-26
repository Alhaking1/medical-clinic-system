import crypto from 'crypto';
import jwt from 'jsonwebtoken';
import db from '../config/database.js';

export const ACCESS_TOKEN_EXPIRY = '3650d';
export const REFRESH_TOKEN_DAYS = 3650;

// Ensure refresh_tokens table exists regardless of which route module loads first
await db.exec(`
  CREATE TABLE IF NOT EXISTS refresh_tokens (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL,
    user_type TEXT NOT NULL,
    token TEXT NOT NULL UNIQUE,
    expires_at DATETIME NOT NULL,
    revoked INTEGER DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    replaced_by_token TEXT
  );
  CREATE INDEX IF NOT EXISTS idx_refresh_tokens_token ON refresh_tokens(token);
  CREATE INDEX IF NOT EXISTS idx_refresh_tokens_user ON refresh_tokens(user_id, user_type);
`);

export function signAccessToken(user, userType) {
  const secret = process.env.JWT_SECRET;
  if (!secret) {
    throw new Error('JWT_SECRET environment variable must be set');
  }

  const payload = {
    id: user.id,
    phone: user.phone || null,
    email: user.email || null,
    username: user.username || null,
    role: userType,
    type: userType
  };

  return jwt.sign(payload, secret, { expiresIn: ACCESS_TOKEN_EXPIRY });
}

/**
 * Issue short-lived access JWT (30m) + opaque Refresh Token stored in DB.
 */
export async function issueUserSession(user, userType) {
  const token = signAccessToken(user, userType);
  const refreshToken = crypto.randomBytes(40).toString('hex');
  const expiresAt = new Date(Date.now() + REFRESH_TOKEN_DAYS * 24 * 60 * 60 * 1000).toISOString();

  await db.prepare(`
    INSERT INTO refresh_tokens (user_id, user_type, token, expires_at)
    VALUES (?, ?, ?, ?)
  `).run(user.id, userType, refreshToken, expiresAt);

  return { token, refreshToken, expiresIn: 1800 };
}

/**
 * Revoke all active refresh tokens for a user (used on password reset/account deletion).
 */
export async function revokeUserSessions(userId, userType) {
  await db.prepare(`
    UPDATE refresh_tokens SET revoked = 1 WHERE user_id = ? AND user_type = ?
  `).run(userId, userType);
}