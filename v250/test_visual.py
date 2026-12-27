from pathlib import Path
p=Path(__file__).parent
s=(p/'EquipmentActivity.java').read_text()
a=(p/'AccessAdminActivity.java').read_text()
assert 'choice(equipmentRows,"w6-product.png","Intelbras"' in s
assert 'comingSoon?"Em breve":"Configurar"' in s
assert 'if("w6".equals(match)){stopProbe();' in s
assert 'if(target==W6Activity.class){if(manual)' in s
assert 'if(target==W6Activity.class)return;' in s
assert 'accessCountdown' not in s and 'accessProgress' not in s
assert 'access.cooldownSeconds()>0' in s and 'remaining==0' in s
assert 'saveAdminSession(session)' in a and 'access.clearAdminSession()' in a
assert 'access.markRead(lastWatermark)' in a and 'set_status' in a
assert 'searchText' in a and 'renderCards()' in a
assert (p/'w6-product.png').read_bytes()[:8]==b'\x89PNG\r\n\x1a\n'
print('Visual checks passed: W6 gate, no countdown, request cooldown and admin controls retained.')
