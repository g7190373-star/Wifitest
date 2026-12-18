from pathlib import Path
import subprocess
import tempfile
import re

root = Path(__file__).resolve().parents[2]
base = (root / 'v239/InstallationHistory.java').read_text()
patch = (root / 'v240/InstallationHistory.java').read_text()
checks = []

def check(condition, name):
    assert condition, name
    checks.append(name)

# The history persistence/migration/deduplication block remains byte-identical.
start = " static final String PREF="
end = " static String day("
check(base[base.index(start):base.index(end)] == patch[patch.index(start):patch.index(end)], "Histórico: persistência, migração, SN/deduplicação e captura intactas")
check('addCard(a,layout,o,false,i,d,query)' in patch and 'addCard(a,layout,o,true,i,d,query)' in patch, "Filtragem: repassa índice original de registros normais e pendentes")
check('chooseModel(a,o,pending,i,d,query)' in patch and 'edit(a,o,i,d,query)' in patch, "Filtragem: operações de edição usam índice original e grupo")
check('parent.dismiss();show(a,query)' in patch, "Edição: restaura filtro após alteração")
check('search.addTextChangedListener' in patch and 'filter.run();' in patch, "Pesquisa: atualiza a lista a cada texto e carga inicial")
check('layout.removeAllViews();int found=0;' in patch and 'if(found==0)' in patch, "Pesquisa: limpa somente views e trata zero resultados")
check('if(!pendingHeader)' in patch and 'if(o==null||!matches(o,query))continue;' in patch, "Pesquisa: cabeçalho pendente somente quando existe correspondência")
check('v.action("Copiar resumo",()->copySummary(a,o),false)' in patch and 'clipboard.setPrimaryClip(clip)' in patch, "Resumo: botão em todos os registros copia texto para Android")
check('android.content.extra.IS_SENSITIVE' in patch, "Resumo: marca conteúdo como sensível para preview do clipboard")
check('search.setSaveEnabled(false)' in patch and 'IME_FLAG_NO_PERSONALIZED_LEARNING' in patch, "Busca: não salva texto no estado da view e solicita desabilitar aprendizado do teclado")
# Existing editing logic remains exactly the same apart from passing/restoring filter.
base_edit = base[base.index(' static void chooseModel('):]
patch_edit = patch[patch.index(' static void chooseModel('):].replace(',AlertDialog parent,String query)',',AlertDialog parent)').replace('show(a,query)','show(a)')
check(base_edit == patch_edit, "Edição: alterações a dados e deduplicação idênticas à base")
# Execute the actual Java helper functions (not a Python translation) in the installed
# source launcher with a minimal JSONObject data stand-in. No Android SDK needed.
def method(name):
    return re.search(r' static (?:String|boolean) '+name+r'\([^\n]*?(?:\n(?= static |\})|(?=\n static |\n\}))', patch, re.S).group(0)
# Extract single lines and the multiline match function explicitly.
names = ['modelName','serial','day','displaySerial','displayModel','searchable','matches','summaryField','summary']
def extract(name):
    pattern = rf'^ static (?:String|boolean) {name}\([^\n]*\)\{{'
    m = re.search(pattern,patch,re.M)
    assert m, name
    # for these helper bodies braces inside strings do not occur except quantifier
    # in serial regex, so use next top-level method rather than brace counting.
    start = m.start()
    nxt = re.search(r'^ static ', patch[m.end():], re.M)
    return patch[start:m.end()+nxt.start()].rstrip()
helpers = '\n'.join(extract(n) for n in names)
program = '''import java.text.SimpleDateFormat;
import java.util.*;
class TestHistory {
static class JSONObject {
    final Map<String,Object> data = new HashMap<>();
    JSONObject put(String k,Object v){data.put(k,v);return this;}
    String optString(String k){Object v=data.get(k);return v==null?"":v.toString();}
    long optLong(String k){Object v=data.get(k);return v instanceof Number?((Number)v).longValue():0L;}
}
    static final String[] MODELS={"TP-Link XX530V","TP-Link XC220-G3","Huawei AX2 (WS7001)"};
''' + helpers + '''
    static int count;
    static void check(boolean truth,String title){if(!truth) throw new AssertionError(title);count++;System.out.println("PASS: "+title);}
    public static void main(String[] args){
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        JSONObject a=new JSONObject().put("login","José.CLI").put("sn","TP123ABC").put("model","TP-Link XX530V").put("date",1797552000000L).put("password","MUST_NOT_LEAK").put("admin","ALSO_PRIVATE").put("ppp","PPPOE_PASSWORD").put("ssid","CLIENT_NETWORK");
        JSONObject b=new JSONObject().put("login","cliente.segundo").put("sn","").put("model","Huawei AX2 (WS7001)").put("date",1797552000000L);
        JSONObject c=new JSONObject().put("login","cliente.terceiro").put("sn","SN_THIRD").put("model","").put("date",1797552000000L);
        check(matches(a,""),"filtro vazio");
        check(matches(a,"   "),"filtro apenas espaços");
        check(matches(a,"JOSE"),"login sem acento e case insensitive");
        check(matches(a,"tp123"),"SN parcial e case insensitive");
        check(matches(a,"XX530V"),"modelo por trecho");
        check(matches(a,"José tp123 xx530v"),"busca por termos em campos distintos");
        check(!matches(a,"José WS7001"),"termo incompatível rejeitado");
        check(!matches(a,"senha"),"não pesquisa campo ausente de senha");
        check(!matches(a,"MUST_NOT_LEAK"),"não pesquisa campos extras");
        check(matches(b,"Huawei"),"pendente aparece por modelo");
        check(matches(b,"não identificado"),"pendente aparece por rótulo de SN");
        check(matches(c,"não informado"),"modelo ausente também pesquisável");
        check(!matches(c,"XX530V"),"modelo desconhecido não equivale a modelo real");
        check(summary(a).equals("Login: José.CLI\\nSN: TP123ABC\\nModelo: TP-Link XX530V\\nData: "+day(a.optLong("date"))),"resumo contém somente quatro campos");
        check(summary(b).contains("SN: Não identificado"),"resumo pendente não inventa SN");
        check(summary(c).contains("Modelo: Não informado"),"resumo não inventa modelo");
        check(!summary(a).contains("MUST_NOT_LEAK")&&!summary(a).contains("PPPOE_PASSWORD")&&!summary(a).contains("ALSO_PRIVATE")&&!summary(a).contains("CLIENT_NETWORK"),"resumo não contém outros campos");
        JSONObject malformed=new JSONObject().put("login","foo\\nbar\\tbaz").put("sn","undefined").put("model","Unknown").put("date",1797552000000L);
        check(summary(malformed).contains("Login: foo bar baz\\nSN: Não identificado\\nModelo: Não informado"),"quebras e campos inválidos não corrompem formato");
        System.out.println("Java tests: "+count+"/"+count);
    }
}
'''
with tempfile.TemporaryDirectory() as dirname:
    source = Path(dirname) / 'TestHistory.java'
    source.write_text(program,encoding='utf-8')
    result = subprocess.run(['java',str(source)],text=True,capture_output=True)
    print(result.stdout,end='')
    if result.returncode:
        print(result.stderr)
        raise SystemExit(result.returncode)
for name in checks:
    print("PASS:",name)
print(f"Static checks: {len(checks)}/{len(checks)}")
