import { DatabaseSync } from 'node:sqlite';
import { randomBytes } from 'node:crypto';
import { ApiError, validId } from './auth.mjs';
import { wasDisabledAtExpiry } from './xui.mjs';

export const PLAN = Object.freeze({ id: 'month30', amountKopecks: 15000, currency: 'RUB', days: 30 });
export function renewalTarget(data, now = Date.now(), days = PLAN.days) {
  const c = data.client;
  if (!c.enable && !wasDisabledAtExpiry(c, now)) throw new ApiError(409, 'client_disabled');
  if (c.expiryTime <= 0) throw new ApiError(409, 'client_expiry_requires_review');
  if (c.totalGB > 0 && data.usedTraffic >= c.totalGB) throw new ApiError(409, 'traffic_depleted');
  if (c.reset > 0 || c.resetDay > 0 || c.resetWeekday > 0)
    throw new ApiError(409, 'client_auto_renewal_requires_review');
  const target = Math.max(now, c.expiryTime) + days * 86400000;
  if (!Number.isSafeInteger(target) || target > 8640000000000000)
    throw new ApiError(409, 'client_expiry_requires_review');
  return target;
}

export function createBilling({ path, panel, instructions, clock = Date.now }) {
  if (!instructions?.trim() || instructions.length > 1000) throw new Error('BILLING_INSTRUCTIONS is required (max 1000 chars)');
  const db = new DatabaseSync(path);
  db.exec(`
    PRAGMA journal_mode=WAL;
    PRAGMA busy_timeout=5000;
    CREATE TABLE IF NOT EXISTS billing_orders (
      id TEXT PRIMARY KEY, account TEXT NOT NULL, amount INTEGER NOT NULL,
      days INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'pending',
      created INTEGER NOT NULL, reference TEXT UNIQUE, confirmed INTEGER,
      before_expiry INTEGER, target_expiry INTEGER, client_id INTEGER,
      lock_until INTEGER NOT NULL DEFAULT 0, last_error TEXT, pending_sync INTEGER NOT NULL DEFAULT 0
    );
    CREATE TABLE IF NOT EXISTS billing_order_resets (
      id INTEGER PRIMARY KEY, order_id TEXT NOT NULL, reset_at INTEGER NOT NULL,
      previous_status TEXT NOT NULL, previous_reference TEXT, before_expiry INTEGER,
      target_expiry INTEGER, client_id INTEGER, last_error TEXT
    );
    CREATE TABLE IF NOT EXISTS billing_account_leases (
      account TEXT PRIMARY KEY, token TEXT NOT NULL, lock_until INTEGER NOT NULL
    );
  `);
  db.exec('BEGIN IMMEDIATE');
  try {
    if (!db.prepare('PRAGMA table_info(billing_orders)').all().some(c => c.name === 'source'))
      db.exec("ALTER TABLE billing_orders ADD COLUMN source TEXT NOT NULL DEFAULT 'app'");
    db.exec('DROP INDEX IF EXISTS billing_one_open_order');
    if (db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='web_checkouts'").get())
      db.exec("UPDATE billing_orders SET source='web' WHERE id IN (SELECT order_id FROM web_checkouts WHERE order_id IS NOT NULL)");
    // Existing APKs have no request key for a new purchase; keep their retry
    // semantics while letting independent website checkouts coexist.
    if (!db.prepare('PRAGMA table_info(billing_orders)').all().some(c => c.name === 'cancelled_at')) {
      db.exec('ALTER TABLE billing_orders ADD COLUMN cancelled_at INTEGER');
      db.exec('DROP INDEX IF EXISTS billing_one_open_app_order');
    }
    if (!db.prepare('PRAGMA table_info(billing_orders)').all().some(c => c.name === 'purchase_key')) {
      db.exec('ALTER TABLE billing_orders ADD COLUMN purchase_key TEXT');
      db.exec('ALTER TABLE billing_orders ADD COLUMN purchase_fingerprint TEXT');
    }
    const legacyIndex = db.prepare("SELECT sql FROM sqlite_master WHERE name='billing_one_open_app_order'").get();
    if (legacyIndex && !legacyIndex.sql.includes('purchase_key')) db.exec('DROP INDEX billing_one_open_app_order');
    db.exec("CREATE UNIQUE INDEX IF NOT EXISTS billing_one_open_app_order ON billing_orders(account) WHERE source='app' AND status<>'paid' AND cancelled_at IS NULL AND purchase_key IS NULL");
    db.exec("CREATE UNIQUE INDEX IF NOT EXISTS billing_app_purchase_key ON billing_orders(account,purchase_key) WHERE source='app' AND purchase_key IS NOT NULL");
    db.exec('COMMIT');
  } catch (error) { db.exec('ROLLBACK'); throw error; }
  const tx = work => {
    db.exec('BEGIN IMMEDIATE');
    try { const result = work(); db.exec('COMMIT'); return result; }
    catch (e) { db.exec('ROLLBACK'); throw e; }
  };
  const find = id => db.prepare('SELECT * FROM billing_orders WHERE id=?').get(id);
  const publicOrder = o => o ? ({
    id: o.id, account: o.account, amountKopecks: o.amount, currency: 'RUB',
    days: o.days, status: o.status, createdAt: o.created,
    expiresAt: o.target_expiry, pendingSync: Boolean(o.pending_sync)
  }) : null;
  function latest(account) {
    return publicOrder(db.prepare("SELECT * FROM billing_orders WHERE account=? AND source='app' AND purchase_key IS NULL AND cancelled_at IS NULL ORDER BY created DESC, rowid DESC LIMIT 1").get(account));
  }
  async function create(account, plan = PLAN, { source = 'app', purchaseKey, fingerprint } = {}) {
    if (!validId(account)) throw new ApiError(400, 'invalid_id');
    if (!['app', 'web'].includes(source)) throw new ApiError(400, 'invalid_order_source');
    if (purchaseKey !== undefined && (source !== 'app' || typeof purchaseKey !== 'string' ||
      !/^[a-zA-Z0-9_-]{32,64}$/.test(purchaseKey) || typeof fingerprint !== 'string'))
      throw new ApiError(400, 'invalid_checkout_token');
    const lookup = () => {
      if (purchaseKey !== undefined) {
        const row = db.prepare("SELECT * FROM billing_orders WHERE account=? AND source='app' AND purchase_key=?").get(account, purchaseKey);
        if (row && row.purchase_fingerprint !== fingerprint) throw new ApiError(409, 'checkout_changed');
        return row;
      }
      return openApp();
    };
    const openApp = () => source === 'app' && db.prepare("SELECT * FROM billing_orders WHERE account=? AND source='app' AND status<>'paid' AND cancelled_at IS NULL AND purchase_key IS NULL").get(account);
    const existing = lookup();
    if (existing) return publicOrder(existing);
    renewalTarget(await panel.getClient(account), clock());
    return tx(() => {
      const concurrent = lookup();
      if (concurrent) return publicOrder(concurrent);
      const id = 'TL-' + randomBytes(12).toString('hex').toUpperCase();
      db.prepare('INSERT INTO billing_orders(id,account,amount,days,created,source,purchase_key,purchase_fingerprint) VALUES(?,?,?,?,?,?,?,?)')
        .run(id, account, plan.amountKopecks, plan.days, clock(), source, purchaseKey ?? null, fingerprint ?? null);
      return publicOrder(find(id));
    });
  }
  async function preview(id) {
    const order = find(id);
    if (!order) throw new ApiError(404, 'order_not_found');
    const data = await panel.getClient(order.account);
    return { order: publicOrder(order), currentExpiry: data.client.expiryTime,
      targetExpiry: order.target_expiry ?? renewalTarget(data, clock(), order.days),
      inboundCount: data.inboundIds.length };
  }
  const active = new Set();
  function providerInvoice(id) {
    return db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='lava_invoices'").get()
      ? db.prepare('SELECT invoice_id,last_error,state FROM lava_invoices WHERE order_id=?').get(id) : null;
  }
  async function confirm(id, paymentReference = null) {
    const invoice = providerInvoice(id);
    const previous = typeof paymentReference === 'string' && paymentReference.startsWith('lava:') &&
      db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='lava_previous_invoices'").get()
      ? db.prepare('SELECT invoice_id FROM lava_previous_invoices WHERE order_id=? AND invoice_id=?').get(id,paymentReference.slice(5)) : null;
    if (invoice && !previous && (!invoice.invoice_id || paymentReference !== 'lava:' + invoice.invoice_id))
      throw new ApiError(409, 'provider_confirmation_required');
    if (active.has(id)) throw new ApiError(409, 'confirmation_in_progress');
    active.add(id);
    let claimed = false;
    let lockedAccount;
    const leaseToken = randomBytes(16).toString('hex');
    try {
      const order = tx(() => {
        const o = find(id);
        if (!o) throw new ApiError(404, 'order_not_found');
        if (o.status === 'paid') return o;
        if (o.cancelled_at != null && (!paymentReference || (!previous && paymentReference !== 'lava:' + invoice?.invoice_id)))
          throw new ApiError(409, 'order_cancelled');
        if (o.lock_until > clock()) throw new ApiError(409, 'confirmation_in_progress');
        // An ambiguous write must finish with its saved absolute target before
        // any other purchase can calculate a later target for the same account.
        if (db.prepare("SELECT id FROM billing_orders WHERE account=? AND id<>? AND status<>'paid' AND target_expiry IS NOT NULL").get(o.account, id))
          throw new ApiError(409, 'account_confirmation_in_progress');
        const lease = db.prepare(`INSERT INTO billing_account_leases(account,token,lock_until) VALUES(?,?,?)
          ON CONFLICT(account) DO UPDATE SET token=excluded.token,lock_until=excluded.lock_until
          WHERE billing_account_leases.lock_until<=?`).run(o.account, leaseToken, clock()+60000, clock());
        if (!lease.changes) throw new ApiError(409, 'account_confirmation_in_progress');
        // Keep legacy references; new confirmations have a stable server-only order reference.
        const reference = o.reference ?? paymentReference ?? 'manual:' + o.id;
        db.prepare("UPDATE billing_orders SET reference=?,status='applying',lock_until=?,last_error=NULL WHERE id=?")
          .run(reference, clock() + 60000, id);
        claimed = true;
        lockedAccount = o.account;
        return find(id);
      });
      if (order.status === 'paid') return publicOrder(order);
      if (order.target_expiry == null) {
        const data = await (panel.prepareRenewal ? panel.prepareRenewal(order.account) : panel.getClient(order.account));
        const target = renewalTarget(data, clock(), order.days);
        // Persist an absolute target BEFORE any remote mutation. A restart or timeout
        // always retries this same target, never adds another paid period.
        tx(() => {
          const lease = db.prepare('SELECT token,lock_until FROM billing_account_leases WHERE account=?').get(order.account);
          if (!lease || lease.token !== leaseToken || lease.lock_until <= clock())
            throw new ApiError(409, 'confirmation_in_progress');
          db.prepare('UPDATE billing_orders SET before_expiry=?,target_expiry=?,client_id=? WHERE id=?')
            .run(data.client.expiryTime, target, data.client.id, id);
        });
      }
      const fixed = find(id);
      const result = await panel.setExpiry(fixed.account, fixed.before_expiry, fixed.target_expiry, fixed.client_id);
      db.prepare("UPDATE billing_orders SET status='paid',confirmed=?,lock_until=0,pending_sync=?,last_error=NULL WHERE id=?")
        .run(clock(), result.pendingSync ? 1 : 0, id);
      return publicOrder(find(id));
    } catch (e) {
      if (claimed) db.prepare(`UPDATE billing_orders SET status='retry',lock_until=0,last_error=?
        WHERE id=? AND status<>'paid' AND EXISTS
        (SELECT 1 FROM billing_account_leases WHERE account=billing_orders.account AND token=?)`)
        .run(e instanceof ApiError ? e.code : 'confirmation_failed', id, leaseToken);
      throw e;
    } finally {
      if (lockedAccount) db.prepare('DELETE FROM billing_account_leases WHERE account=? AND token=?').run(lockedAccount, leaseToken);
      active.delete(id);
    }
  }
  function cancel(id, expectedInvoice = null) {
    return tx(() => {
      const o = find(id);
      if (!o) throw new ApiError(404, 'order_not_found');
      if (o.status === 'cancelled') return publicOrder(o);
      if (o.status !== 'pending' || o.reference != null || o.target_expiry != null || o.lock_until > clock())
        throw new ApiError(409, 'order_cannot_cancel');
      const invoice = providerInvoice(id);
      if (invoice && (invoice.state !== 'ready' || !expectedInvoice || invoice.invoice_id !== expectedInvoice))
        throw new ApiError(409, 'invoice_requires_review');
      db.prepare("UPDATE billing_orders SET status='cancelled',cancelled_at=? WHERE id=?").run(clock(), id);
      return publicOrder(find(id));
    });
  }
  async function reset(id) {
    if (providerInvoice(id)) throw new ApiError(409, 'provider_order_cannot_reset');
    if (active.has(id)) throw new ApiError(409, 'confirmation_in_progress');
    active.add(id);
    let claimed = false;
    try {
      const order = tx(() => {
        const o = find(id);
        if (!o) throw new ApiError(404, 'order_not_found');
        if (o.status === 'paid') throw new ApiError(409, 'paid_order_cannot_reset');
        if (o.cancelled_at != null) throw new ApiError(409, 'order_cancelled');
        if (o.lock_until > clock()) throw new ApiError(409, 'confirmation_in_progress');
        db.prepare('UPDATE billing_orders SET lock_until=? WHERE id=?').run(clock() + 60000, id);
        claimed = true;
        return o;
      });
      if (order.target_expiry != null) {
        // An ambiguous remote write may already have extended the client. Never
        // erase the absolute target in that case: retry the original confirmation.
        const data = await panel.getClient(order.account);
        if (data.client.id !== order.client_id || data.client.expiryTime !== order.before_expiry)
          throw new ApiError(409, 'order_reset_requires_review');
      }
      return tx(() => {
        db.prepare(`INSERT INTO billing_order_resets(order_id,reset_at,previous_status,
          previous_reference,before_expiry,target_expiry,client_id,last_error) VALUES(?,?,?,?,?,?,?,?)`)
          .run(id, clock(), order.status, order.reference, order.before_expiry,
            order.target_expiry, order.client_id, order.last_error);
        db.prepare(`UPDATE billing_orders SET status='pending',reference=NULL,confirmed=NULL,
          before_expiry=NULL,target_expiry=NULL,client_id=NULL,lock_until=0,last_error=NULL,pending_sync=0 WHERE id=?`).run(id);
        return publicOrder(find(id));
      });
    } finally {
      if (claimed) db.prepare('UPDATE billing_orders SET lock_until=0 WHERE id=?').run(id);
      active.delete(id);
    }
  }
  return {
    plan: PLAN, instructions, create, latest, preview, confirm, reset, cancel,
    get: (id, source) => { const row = find(id); return publicOrder(row && (!source || row.source === source) ? row : null); },
    list: () => db.prepare('SELECT * FROM billing_orders ORDER BY created DESC, rowid DESC LIMIT 100').all()
      .map(o => ({ ...publicOrder(o), provider: providerInvoice(o.id) ? 'lava' : null, reference: o.reference, error: o.last_error ?? providerInvoice(o.id)?.last_error })),
    close: () => db.close()
  };
}
