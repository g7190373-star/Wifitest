"""Guardrails for the integration; these are static checks, not device tests."""
from pathlib import Path
from difflib import unified_diff
root=Path(__file__).resolve().parent
dash=(root/'EquipmentActivity.java').read_text()
prev=(root.parent/'v242'/'EquipmentActivity.java').read_text()
visual=(root/'AppVisuals.java').read_text()
ui=(root/'DiagnosticActivity.java').read_text()
checks={
 '3 modelos preservados':all(c in dash and c in prev for c in ['MainActivity.class','XcActivity.class','HuaweiActivity.class']),
 'atalho apenas explícito':dash.count('openModel(DiagnosticActivity.class,true)')==1 and '()->openDiagnostic()' in dash,
 'guarda do atualizador': 'if(UpdateManager.isBusy())' in dash and 'if(UpdateManager.isBusy())' in ui,
 'atualizador não removido': 'checkForUpdate(false)' in dash and '()->showUpdates()' in dash,
 'internet opt-in': 'includeInternet.setChecked(false)' in ui and 'includeInternet.isChecked()' in ui,
 'diagnóstico iniciado por usuário':'NetworkDiagnostics.start(' in ui and ui.count('NetworkDiagnostics.start(')==1 and 'beginRun()' in ui,
 'cancelamento e ciclo de atividade': 'job.cancel()' in ui and 'onStop()' in ui and 'onDestroy()' in ui,
 'tema e insets': 'new AppVisuals(this)' in ui and 'WindowInsets.Type.systemBars()' in ui,
 'sem alteração da rede pela UI':all(x not in ui for x in ['bindProcessToNetwork','setWifiEnabled','WebView','setWifi','setPassword']),
 'status explícito': all(s in ui for s in ['Não confirmado','Falha no teste','Não realizado']),
 'opções antigas mantidas': all(s in visual for s in ['Histórico de configuração','Alterar tema','Atualizações','Sobre o Sistema']),
}
for k,v in checks.items(): print(('PASS' if v else 'FAIL')+': '+k)
assert all(checks.values()),'Falha nos testes estáticos da integração'
print(f'{len(checks)}/{len(checks)} verificações estáticas')
