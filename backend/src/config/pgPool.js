import { AsyncLocalStorage } from 'node:async_hooks';
import pg from 'pg';
import dotenv from 'dotenv';

dotenv.config();

const { Pool, types } = pg;

// Return BIGINT / int8 (including COUNT(*)) as JS numbers to match better-sqlite3 behavior
types.setTypeParser(20, (val) => (val === null ? null : Number(val)));

let connectionString = process.env.DATABASE_URL;
const isServerless = Boolean(process.env.VERCEL);

// On serverless (Vercel), automatically use Supabase Transaction Pooler (port 6543)
// to avoid EMAXCONNSESSION (pool_size: 15) on Session Pooler (port 5432).
if (
  isServerless &&
  connectionString &&
  /\.pooler\.supabase\.com:5432\b/i.test(connectionString)
) {
  connectionString = connectionString.replace(/:5432\b/, ':6543');
}

export const isPostgresConfigured = Boolean(
  connectionString &&
    !connectionString.includes('[YOUR-DATABASE-PASSWORD]') &&
    /^postgres(ql)?:\/\//i.test(connectionString)
);

export const pgPool = isPostgresConfigured
  ? new Pool({
      connectionString,
      ssl: { rejectUnauthorized: false },
      max: Number(process.env.PG_POOL_MAX || (isServerless ? 2 : 10)),
      idleTimeoutMillis: isServerless ? 5000 : 30000,
      connectionTimeoutMillis: 25000,
      allowExitOnIdle: isServerless,
    })
  : null;

const txStorage = new AsyncLocalStorage();

/**
 * Convert SQLite '?' placeholders to PostgreSQL '$1, $2, ...'
 * (ignores '?' inside single-quoted string literals).
 */
export function convertPlaceholders(sql) {
  let index = 0;
  let inSingleQuote = false;
  let out = '';
  for (let i = 0; i < sql.length; i++) {
    const ch = sql[i];
    if (ch === "'") {
      if (inSingleQuote && sql[i + 1] === "'") {
        out += "''";
        i++;
        continue;
      }
      inSingleQuote = !inSingleQuote;
      out += ch;
    } else if (ch === '?' && !inSingleQuote) {
      index++;
      out += `$${index}`;
    } else {
      out += ch;
    }
  }
  return out;
}

/**
 * Replace SQLite DATE(expr) with PostgreSQL CAST(expr AS DATE), handling nested parens.
 */
function replaceDateFuncCalls(sql) {
  let out = '';
  let i = 0;
  while (i < sql.length) {
    // Match word boundary followed by DATE( (case-insensitive)
    if (
      /[dD]/.test(sql[i]) &&
      (i === 0 || !/[a-zA-Z0-9_]/.test(sql[i - 1])) &&
      /^DATE\s*\(/i.test(sql.slice(i))
    ) {
      const openIdx = sql.indexOf('(', i);
      let depth = 1;
      let j = openIdx + 1;
      let inQuote = false;
      while (j < sql.length && depth > 0) {
        const ch = sql[j];
        if (ch === "'") {
          if (inQuote && sql[j + 1] === "'") {
            j += 2;
            continue;
          }
          inQuote = !inQuote;
        } else if (!inQuote) {
          if (ch === '(') depth++;
          else if (ch === ')') depth--;
        }
        j++;
      }
      if (depth === 0) {
        const inner = sql.slice(openIdx + 1, j - 1);
        out += `CAST(${replaceDateFuncCalls(inner)} AS DATE)`;
        i = j;
        continue;
      }
    }
    out += sql[i];
    i++;
  }
  return out;
}

/**
 * Translate common SQLite idioms to PostgreSQL equivalents.
 */
export function normalizeSqlForPg(rawSql) {
  let sql = rawSql.trim();
  const isInsertOrIgnore = /^\s*INSERT\s+OR\s+IGNORE\s+INTO\s+/i.test(sql);
  if (isInsertOrIgnore) {
    sql = sql.replace(/^\s*INSERT\s+OR\s+IGNORE\s+INTO\s+/i, 'INSERT INTO ');
  }

  // Convert SQLite placeholders first so datetime regex sees $n
  sql = convertPlaceholders(sql);

  // Convert datetime('now', '-' || $n || ' hours')
  sql = sql.replace(
    /datetime\s*\(\s*'now'\s*,\s*'-'\s*\|\|\s*(\$\d+)\s*\|\|\s*' hours'\s*\)/gi,
    "(NOW() - ($1 || ' hours')::interval)"
  );

  // Convert datetime('now')
  sql = sql.replace(/datetime\s*\(\s*'now'\s*\)/gi, 'NOW()');

  // Convert date('now', '-N days')
  sql = sql.replace(
    /\bdate\s*\(\s*'now'\s*,\s*'-\s*(\d+)\s+days'\s*\)/gi,
    "(CURRENT_DATE - INTERVAL '$1 days')::date"
  );

  // Convert date('now')
  sql = sql.replace(/\bdate\s*\(\s*'now'\s*\)/gi, 'CURRENT_DATE');

  // Convert SQLite DATE(expr) -> CAST(expr AS DATE)
  sql = replaceDateFuncCalls(sql);

  // Convert SQLite json_extract(col, '$.key') -> PostgreSQL safe jsonb lookup
  sql = sql.replace(
    /\bjson_extract\s*\(\s*([a-zA-Z_][a-zA-Z0-9_.]*)\s*,\s*'\$\.([a-zA-Z0-9_]+)'\s*\)/gi,
    "(CASE WHEN $1 IS NULL OR LEFT(TRIM($1), 1) <> '{' THEN NULL ELSE ($1::jsonb->>'$2') END)"
  );

  // Prevent PostgreSQL 42P18: "could not determine data type of parameter $n"
  // when a bare placeholder is checked with IS NULL / IS NOT NULL
  sql = sql.replace(/(\$\d+)\s+IS\s+NOT\s+NULL\b/gi, 'CAST($1 AS TEXT) IS NOT NULL');
  sql = sql.replace(/(\$\d+)\s+IS\s+NULL\b/gi, 'CAST($1 AS TEXT) IS NULL');

  // TEXT date column comparisons against CURRENT_DATE need ::text cast
  sql = sql.replace(
    /(\b[a-zA-Z_][a-zA-Z0-9_]*\.)?date\s*(>=|<=|>|<|=)\s*CURRENT_DATE\b/gi,
    '$1date $2 CURRENT_DATE::text'
  );

  if (isInsertOrIgnore && !/\bON\s+CONFLICT\b/i.test(sql)) {
    sql = sql.replace(/;?\s*$/, ' ON CONFLICT DO NOTHING');
  }

  return sql;
}

function normalizeParams(args) {
  if (args.length === 1 && Array.isArray(args[0])) {
    return args[0];
  }
  return args;
}

function getExecutor() {
  return txStorage.getStore() || pgPool;
}

export async function pgQuery(sql, params = []) {
  const executor = getExecutor();
  if (!executor) throw new Error('DATABASE_URL is not configured for PostgreSQL/Supabase');
  const pgSql = normalizeSqlForPg(sql);
  return executor.query(pgSql, params);
}

export async function pgGet(sql, params = []) {
  const res = await pgQuery(sql, params);
  return res.rows[0] ?? null;
}

export async function pgAll(sql, params = []) {
  const res = await pgQuery(sql, params);
  return res.rows;
}

export async function pgWithTransaction(fn) {
  if (!pgPool) throw new Error('DATABASE_URL is not configured for PostgreSQL/Supabase');
  const existingClient = txStorage.getStore();
  if (existingClient) {
    return fn({
      query: (sql, params = []) => existingClient.query(normalizeSqlForPg(sql), params),
      get: async (sql, params = []) =>
        (await existingClient.query(normalizeSqlForPg(sql), params)).rows[0] ?? null,
      all: async (sql, params = []) =>
        (await existingClient.query(normalizeSqlForPg(sql), params)).rows,
    });
  }

  const client = await pgPool.connect();
  try {
    await client.query('BEGIN');
    const result = await txStorage.run(client, () =>
      fn({
        query: (sql, params = []) => client.query(normalizeSqlForPg(sql), params),
        get: async (sql, params = []) =>
          (await client.query(normalizeSqlForPg(sql), params)).rows[0] ?? null,
        all: async (sql, params = []) =>
          (await client.query(normalizeSqlForPg(sql), params)).rows,
      })
    );
    await client.query('COMMIT');
    return result;
  } catch (err) {
    await client.query('ROLLBACK').catch(() => {});
    throw err;
  } finally {
    client.release();
  }
}

const TABLES_WITHOUT_ID = new Set(['system_settings']);

/**
 * Async better-sqlite3 compatible wrapper backed by PostgreSQL (Supabase).
 */
export const pgDb = {
  isPostgres: true,

  prepare(rawSql) {
    const trimmed = rawSql.trim();
    const isPragma = /^\s*PRAGMA\b/i.test(trimmed);

    return {
      async get(...args) {
        if (isPragma) return null;
        const params = normalizeParams(args);
        const res = await pgQuery(trimmed, params);
        return res.rows[0] ?? undefined;
      },

      async all(...args) {
        if (isPragma) return [];
        const params = normalizeParams(args);
        const res = await pgQuery(trimmed, params);
        return res.rows;
      },

      async run(...args) {
        if (isPragma) return { changes: 0, lastInsertRowid: null };
        const params = normalizeParams(args);
        let sql = normalizeSqlForPg(trimmed).replace(/;?\s*$/, '');

        const insertMatch = sql.match(/^INSERT\s+INTO\s+"?([a-zA-Z0-9_]+)"?/i);
        const needsReturning =
          insertMatch &&
          !TABLES_WITHOUT_ID.has(insertMatch[1].toLowerCase()) &&
          !/\bRETURNING\b/i.test(sql);

        if (needsReturning) {
          sql += ' RETURNING id';
        }

        const executor = getExecutor();
        if (!executor) throw new Error('DATABASE_URL is not configured for PostgreSQL/Supabase');
        const res = await executor.query(sql, params);
        return {
          changes: res.rowCount ?? 0,
          lastInsertRowid: res.rows?.[0]?.id ?? null,
        };
      },
    };
  },

  async exec(rawSql) {
    const trimmed = rawSql.trim();
    if (!trimmed) return this;
    // Schema migrations and PRAGMAs are already applied on Supabase
    if (/\b(PRAGMA|AUTOINCREMENT|CREATE\s+TABLE|CREATE\s+INDEX|ALTER\s+TABLE)\b/i.test(trimmed)) {
      return this;
    }
    const executor = getExecutor();
    if (!executor) throw new Error('DATABASE_URL is not configured for PostgreSQL/Supabase');
    await executor.query(normalizeSqlForPg(trimmed));
    return this;
  },

  pragma() {
    return [];
  },

  transaction(fn) {
    return async (...args) => {
      return pgWithTransaction(async () => fn(...args));
    };
  },
};

export async function checkSupabaseConnection() {
  if (!pgPool) return { connected: false, reason: 'DATABASE_URL not configured' };
  const res = await pgPool.query(
    "SELECT COUNT(*)::int AS table_count FROM information_schema.tables WHERE table_schema = 'public'"
  );
  return {
    connected: true,
    tables: res.rows[0]?.table_count ?? 0,
  };
}

export default pgPool;
