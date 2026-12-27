from pathlib import Path
p=Path(__file__).parent
e=(p/'EquipmentActivity.java').read_text()
a=(p/'AccessControl.java').read_text()
ui=(p/'AppVisuals.java').read_text()
assert 'if(!access.allowed())' in e
assert 'if(opening||!access.allowed())return;' in e
assert 'access.refresh(false,()->' in e
assert e.count('startActivity(intent);')==1
assert 'Acesso administrativo' in ui
assert 'NetworkCapabilities.NET_CAPABILITY_VALIDATED' in a
assert 'AndroidKeyStore' in a
assert 'boot' in a and 'wall-startWall<LEASE' in a and 'e-start<LEASE' in a
assert 'wifi-config-installation-v1' in a
assert 'SUPABASE_SERVICE_ROLE_KEY' not in a
print('PASS: 10 static access-gate assertions')
