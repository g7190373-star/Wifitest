from pathlib import Path
p=Path(__file__).parent
a=(p/'AccessControl.java').read_text()
e=(p/'EquipmentActivity.java').read_text()
u=(p/'AccessAdminActivity.java').read_text()
sql=(p/'unlock_migration.sql').read_text()
edge=(p/'access-edge.ts').read_text()
assert 'LEASE=' not in a and 'BOOT_COUNT' not in a and 'wall-startWall' not in a
assert '"approved".equals(prefs.getString("status",""))&&!binding.isEmpty()&&binding.equals' in a
assert 'remove("binding")' in a and '"blocked".equals(s)' in a
assert 'checkedNetwork=null;checkedAt=-1' in a and 'net.equals(checkedNetwork)' in a
assert 'equipmentRows.setVisibility(permitted?View.VISIBLE:View.GONE)' in e and 'accessPanel.setVisibility(permitted?View.GONE:View.VISIBLE)' in e
assert 'class LockMark' in e and 'Solicitar desbloqueio' in e
assert 'requestUnlock' in e and 'unlockSending' in e
assert 'access.refresh(true,()->{checkingLaunch=false' in e
assert 'unlock_requested_at' in u and 'SOLICITAÇÃO DE DESBLOQUEIO' in u
assert 'postDelayed(autoRefresh,15000)' in u
assert 'coalesce(unlock_requested_at,ts)' in sql and "p_action='request_unlock' and status='blocked'" in sql
assert '"request_unlock"' in edge
print('PASS: 12 static authorization and unlock assertions')
