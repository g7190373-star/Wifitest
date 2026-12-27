from pathlib import Path
p=Path(__file__).parent
a=(p/'AccessControl.java').read_text();e=(p/'EquipmentActivity.java').read_text();u=(p/'AccessAdminActivity.java').read_text();s=(p/'admin_session_migration.sql').read_text()
assert "interval '30 minutes'" in s and 'retry_after_seconds' in s
assert 'p_status=\'persist\'' in s and "'infinity'::timestamptz" in s and 'owner_hash=h' in s
assert 'seen_at=greatest(seen_at,watermark)' in s and 'unlock_requested_at>session_seen' in s
assert 'AES/GCM/NoPadding' in a and 'AndroidKeyStore' in a and 'readAdminSession()' in a
assert 'saveAdminSession(session)' in u and 'session=access.adminSession()' in u
assert 'onDestroy(){closed=true;timer.removeCallbacks(autoRefresh);session="";' in u
assert 'void logout()' in u and 'clearAdminSession()' in u
assert 'cooldownSeconds()' in a and 'retry_after_seconds' in a
assert 'Reenviar em ' in e and 'accessAction.setEnabled(!unlockSending&&remaining==0)' in e
assert 'this::verifyAccessNow' in e and 'Consulta concluída' in e and 'Verificando acesso…' in e
assert 'adminBadge' in e and 'access.unread(' in e
assert 'markRead(lastWatermark)' in u and 'Solicitações' in u
assert 'wallet' not in a
print('PASS: 12 static session, cooldown, UI and unread assertions')
