import dotenv from 'dotenv';
import fs from 'fs';
import path from 'path';
import { isPostgresConfigured, pgDb, checkSupabaseConnection } from './pgPool.js';

dotenv.config();

let db;

if (isPostgresConfigured) {
  db = pgDb;
  console.log('✅ قاعدة البيانات: وضع PostgreSQL / Supabase مفعل');
  if (!process.env.VERCEL) {
    checkSupabaseConnection()
      .then((status) => {
        if (status.connected) {
          console.log(`   🐘 Supabase متصل بنجاح (${status.tables} جدول)`);
        } else {
          console.warn('   ⚠️ تعذر الاتصال بـ Supabase:', status.reason);
        }
      })
      .catch((err) => {
        console.error('   ❌ خطأ فحص اتصال Supabase:', err.message);
      });
  }
} else {
  const { default: Database } = await import('better-sqlite3');
  const dbPath = process.env.DATABASE_PATH || './data/medical.db';
  const dbDir = path.dirname(dbPath);

  if (!fs.existsSync(dbDir)) {
    fs.mkdirSync(dbDir, { recursive: true });
    console.log('📁 أنشئ مجلد قاعدة البيانات:', dbDir);
  }

  const SQLITE_HEADER = Buffer.from('SQLite format 3\0', 'utf8');

  function isValidSqlite(filePath) {
    try {
      if (!fs.existsSync(filePath)) return null;
      const stat = fs.statSync(filePath);
      if (stat.size === 0) return false;
      const fd = fs.openSync(filePath, 'r');
      const header = Buffer.alloc(16);
      fs.readSync(fd, header, 0, 16, 0);
      fs.closeSync(fd);
      return header.equals(SQLITE_HEADER);
    } catch (err) {
      console.error('⚠️  خطأ في فحص الملف:', err.message);
      return false;
    }
  }

  const validity = isValidSqlite(dbPath);

  if (validity === false) {
    const corrupted = `${dbPath}.corrupted.${Date.now()}`;
    console.error('❌ ملف قاعدة البيانات تالف — سيُعاد تسميته إلى:', corrupted);
    try {
      fs.renameSync(dbPath, corrupted);
      for (const suffix of ['-wal', '-shm', '-journal']) {
        const f = dbPath + suffix;
        if (fs.existsSync(f)) {
          fs.renameSync(f, corrupted + suffix);
        }
      }
    } catch (err) {
      console.error('⚠️  فشل في إعادة التسمية:', err.message);
      fs.unlinkSync(dbPath);
    }
  }

  db = new Database(dbPath);
  db.pragma('foreign_keys = ON');
  db.pragma('journal_mode = WAL');
  db.pragma('busy_timeout = 5000');
  db.pragma('synchronous = NORMAL');
  db.isPostgres = false;

  const sizeKB = (fs.statSync(dbPath).size / 1024).toFixed(2);
  console.log('✅ قاعدة البيانات متصلة (SQLite):', dbPath);
  console.log(`   📊 الحجم: ${sizeKB} KB`);
}

export { isPostgresConfigured };
export default db;
