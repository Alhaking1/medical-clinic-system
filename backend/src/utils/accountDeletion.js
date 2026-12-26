import db from '../config/database.js';
import { revokeUserSessions } from './session.js';

async function safeDelete(sql, ...params) {
  try {
    await db.prepare(sql).run(...params);
  } catch (err) {
    if (!String(err.message || '').includes('no such table')) {
      throw err;
    }
  }
}

/**
 * Permanently delete a patient account and associated personal/clinical records
 * inside a transaction, and revoke active refresh sessions.
 */
export async function deletePatientAccountData(patientId) {
  const patient = await db.prepare('SELECT id, full_name, phone FROM patients WHERE id = ?').get(patientId);
  if (!patient) return null;

  const runDeletion = db.transaction(async () => {
    await safeDelete('DELETE FROM medical_records WHERE user_id = ?', patientId);
    await safeDelete('DELETE FROM family_members WHERE user_id = ?', patientId);
    await safeDelete('DELETE FROM appointment_reviews WHERE user_id = ?', patientId);
    await safeDelete('DELETE FROM offer_bookings WHERE patient_id = ?', patientId);
    await safeDelete('DELETE FROM wallet_deposit_requests WHERE patient_id = ?', patientId);
    await safeDelete('DELETE FROM wallet_transactions WHERE patient_id = ?', patientId);

    const convs = await db.prepare('SELECT id FROM chat_conversations WHERE patient_id = ?').all(patientId);
    for (const c of convs) {
      await safeDelete('DELETE FROM chat_messages WHERE conversation_id = ?', c.id);
    }
    await safeDelete('DELETE FROM chat_conversations WHERE patient_id = ?', patientId);

    const rxs = await db.prepare('SELECT id FROM prescriptions WHERE patient_id = ?').all(patientId);
    for (const rx of rxs) {
      await safeDelete('DELETE FROM prescription_items WHERE prescription_id = ?', rx.id);
    }
    await safeDelete('DELETE FROM prescriptions WHERE patient_id = ?', patientId);

    const appts = await db.prepare('SELECT id FROM appointments WHERE user_id = ?').all(patientId);
    for (const apt of appts) {
      await safeDelete('DELETE FROM queue WHERE appointment_id = ?', apt.id);
      await safeDelete('DELETE FROM payments WHERE appointment_id = ?', apt.id);
      await safeDelete('UPDATE doctor_commission_history SET appointment_id = NULL WHERE appointment_id = ?', apt.id);
    }
    await safeDelete('DELETE FROM appointments WHERE user_id = ?', patientId);

    await safeDelete('DELETE FROM notifications WHERE user_id = ? AND user_type = ?', patientId, 'patient');
    await safeDelete('DELETE FROM registration_requests WHERE user_id = ? AND type = ?', patientId, 'patient');

    if (patient.phone && !String(patient.phone).startsWith('google_')) {
      await safeDelete('DELETE FROM otp_codes WHERE phone = ?', patient.phone);
    }

    await revokeUserSessions(patientId, 'patient');
    await db.prepare('DELETE FROM patients WHERE id = ?').run(patientId);
  });

  await runDeletion();
  return patient;
}