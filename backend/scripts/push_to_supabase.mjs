import fs from 'fs';
import dotenv from 'dotenv';
import pg from 'pg';
import Database from 'better-sqlite3';

dotenv.config();

const connectionString = process.env.DATABASE_URL;
if (!connectionString || connectionString.includes('[YOUR-DATABASE-PASSWORD]')) {
  console.error('ERROR: DATABASE_URL is missing or still contains [YOUR-DATABASE-PASSWORD]');
  process.exit(1);
}

const client = new pg.Client({
  connectionString,
  ssl: { rejectUnauthorized: false },
  connectionTimeoutMillis: 15000,
});

try {
  console.log('Connecting to Supabase Postgres...');
  await client.connect();
  console.log('CONNECTED_OK');

  console.log('Running schema migration (20261226000000_full_schema.sql)...');
  const schemaSql = fs.readFileSync('./supabase/migrations/20261226000000_full_schema.sql', 'utf8');
  await client.query(schemaSql);
  console.log('SCHEMA_OK');

  console.log('Running data import (seed_full_data.sql)...');
  const seedSql = fs.readFileSync('./supabase/seed_full_data.sql', 'utf8');
  await client.query(seedSql);
  console.log('DATA_OK');

  // Verify row counts side-by-side
  const sqliteDb = new Database('./data/medical.db', { readonly: true });
  const tables = sqliteDb
    .prepare("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name")
    .all()
    .map(r => r.name);

  let sqliteTotal = 0;
  let pgTotal = 0;
  let mismatches = 0;

  console.log('\n=== VERIFICATION (SQLite vs Supabase) ===');
  for (const t of tables) {
    const sCount = sqliteDb.prepare(`SELECT COUNT(*) as c FROM "${t}"`).get().c;
    const pRes = await client.query(`SELECT COUNT(*)::int as c FROM public."${t}"`);
    const pCount = pRes.rows[0].c;
    sqliteTotal += sCount;
    pgTotal += pCount;
    const status = sCount === pCount ? 'OK' : 'MISMATCH';
    if (status !== 'OK') mismatches++;
    console.log(`${status.padEnd(8)} sqlite=${String(sCount).padStart(4)}  supabase=${String(pCount).padStart(4)}  ${t}`);
  }
  sqliteDb.close();

  console.log('=========================================');
  console.log(`TABLES: ${tables.length}, SQLITE_TOTAL: ${sqliteTotal}, SUPABASE_TOTAL: ${pgTotal}, MISMATCHES: ${mismatches}`);
  if (mismatches === 0) {
    console.log('MIGRATION_VERIFIED_100_PERCENT');
  } else {
    process.exitCode = 2;
  }
} catch (err) {
  console.error('MIGRATION_ERROR:', err.message);
  process.exitCode = 1;
} finally {
  await client.end().catch(() => {});
}
