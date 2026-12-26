import dotenv from 'dotenv';

dotenv.config();

// Fail fast before opening SQLite or importing heavy modules if JWT_SECRET is missing or weak in production
if (!process.env.JWT_SECRET || (process.env.NODE_ENV === 'production' && process.env.JWT_SECRET.length < 32)) {
  console.error('❌ FATAL: JWT_SECRET environment variable must be set (and >= 32 chars in production)');
  process.exit(1);
}
