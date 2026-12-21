# Extrator Intelbras Bifrost — QA de segurança e aceitação (APK separado)

**Escopo:** preparar material técnico para futura integração por análise do painel de equipamento próprio/autorizado. O extrator não é configurador, scanner de credenciais, capturador de tráfego bruto ou mecanismo para contornar autenticação. Não há validação física do firmware Bifrost nesta etapa. Não supor IP, usuário, senha, endpoints ou DOM de outro equipamento.

## 1. Critérios de liberação obrigatórios (P0)

1. **Seleção de rede:** identificar a instância de Network com transporte Wi-Fi e LinkProperties. Não usar default Android quando ele for 4G/5G. A origem permitida nasce do gateway IPv4 privado REAL dessa rede, com esquema, host literal e porta selecionados explicitamente; sem varredura de subnet, IP público, hostnames externos ou tentativa de outros equipamentos. Sem gateway válido/ambiguidade Wi-Fi, exibir indisponibilidade e não conectar automaticamente. Se houver opção de IP manual, limitar explicitamente a dispositivo/local autorizado e confirmar que pertence à rede atual.
2. **Isolamento:** solicitações de sondagem próprias via Network.openConnection e DNS/sockets da mesma Network. Se a WebView necessitar binding do processo, fazê-lo apenas no APK separado, antes de carregar painel; nunca reaproveitar conexão de celular. Validar rede/rota antes de cada entrada/captura, observar mudança/perda e destruir/parar a WebView antes de liberar/restaurar o binding original. Não modificar Wi-Fi/VPN/DNS/roteador.
3. **Somente origem autorizada:** comparar origin exata (esquema, host literal, porta efetiva), não contains/sufixo/prefixo frouxo. Rejeitar userInfo, host não literal, IPv4 ambíguo/loopback, esquemas intent/file/content/data/javascript, links externos, frames e popups externos; não abrir navegador/loja/apps externos ou fazer download. HTTPS exige validação normal — não chamar proceed em erro SSL. HTTP local pode ser necessário pelo firmware; explicitar o risco restrito ao gateway de teste, jamais liberar tráfego HTTP para qualquer host.
4. **Atenção à limitação real da WebView:** Android informa que shouldOverrideUrlLoading não é chamado para POST nem para loadUrl iniciado pelo app; shouldInterceptRequest não é chamado para todas as classes de URL e, sobretudo, não intercepta os destinos posteriores a um redirect. Portanto esses callbacks sozinhos não comprovam confinamento. Bloquear redirects externos de navegação/subrecursos, service workers, requests alternativos, formulário, WebSocket e downloads por arquitetura/testes. Para modo estrito, transporte próprio GET/HEAD com redirects desativados/validação a cada hop e falha fechada é preferível. Se uma WebView interativa não permitir garantir isolamento de todo tráfego, não anunciar "somente origem" como garantia absoluta; bloquear quando houver evidência de saída e registrar limitação até teste físico.
5. **Read-only:** nenhum script do app pode clicar, preencher, enviar formulário, recrear/replay de requests, alterar estado, executar POST/PUT/PATCH/DELETE, aceitar conflito, termos, trocar/resetar senha, reiniciar ou aplicar configuração. GET também pode ter efeitos em firmwares incorretos: não fazer crawling automático nem invocar endpoints desconhecidos. Sondagem básica do painel/páginas explicitamente solicitadas, sem ações de escrita.
6. **Login e navegação:** se o modo for estritamente GET/HEAD, bloquear outros métodos inclusive autenticação, informar que páginas autenticadas não puderam ser capturadas. Se escopo permitir login manual, somente por usuário em equipamento autorizado; distinguir POST de autenticação iniciado pelo usuário (não forjado pelo extrator) de POST de configuração. Não gravar qualquer corpo/valor/credencial, não repetir automaticamente login/tentativas/admin takeover. Não transformar 401/403 em sucesso ou senha incorreta.
7. **Se houver instrumentação JS:** observação limitada a metadados de DOM/requests que já ocorrem; nenhum novo fetch/XHR para vasculhar endpoints, nenhum dispatchEvent, submit(), click(), alteração de inputs ou do método/corpo/headers. Hook não deve mudar valor retornado, timing sem necessidade ou comportamento do firmware. Respostas não precisam de clone/cópia se objetivo é somente shape. Nada de código recebido do painel executado no contexto nativo. Evitar addJavascriptInterface privilegiada exposta a páginas/frames não confiáveis; preferir evaluateJavascript com script fixo e resultado validado novamente no Java. Rejeitar dados de origem ou sessão incorreta; tratar respostas JSON como não confiáveis.
8. **WebView defensiva:** bloquear acesso a file/content, acesso universal/file URL e mixed content; desativar debug em release, janelas múltiplas/popups, file chooser, downloads, geolocalização/câmera/mic/permissões não necessárias, HTTP auth não solicitado. Desativar gravação de formulários/autosave de credenciais; cookies de terceiros off. Cookies/DOM Storage necessários ao login autorizado ficam no contexto transitório da página, nunca na captura/exportação. Limpar dados de sessão privada ao encerrar/resetar coleta, sem interferir em outro app. Proibir telemetria/nuvem automática e backups de conteúdo sensível.
9. **Metadados seguros por construção:** política de ALLOWLIST e normalização tanto no JS quanto no Java antes de armazenar/exibir/exportar. Regex de "aparência segura" não protege segredos/PII, pois keys, paths, IDs e textos podem ser valores de cliente. Não imprimir payload bruto em console/logcat nem incluir exceções com URLs/headers. Nada de captura de tela ou HTML bruto.
10. **Exportação:** somente comando explícito do usuário, arquivo JSON/ZIP exclusivamente sanitizado e nome neutro (sem nome/login/SSID/SN/IP público do cliente). Preferir ACTION_CREATE_DOCUMENT e seletor local (EXTRA_LOCAL_ONLY se cabível), sem acesso amplo ao armazenamento; não publicar, enviar e-mail/upload/compartilhar por conta própria. Se o seletor puder disponibilizar um provedor de nuvem, é escolha explícita do usuário, não upload do app. Fechar/cancelar seletor não envia nada. Exibir count, formato, aviso de revisão e opção Limpar coleta. Não pedir login do GitHub, token ou permissões de mídia/arquivos gerais.

## 2. Contrato de dados para captura segura

| Dado | Permitido (quando necessário) | Proibido mesmo em modo debug ou exportação |
|---|---|---|
| Página / URL | Origem de teste/local, rota template do painel aprovada, contagem de segmentos; rótulo de fase selecionado pelo técnico (fábrica/configurada/internet/Wi-Fi/status) | URL integral; query/fragmento/userInfo; valores em path; tokens/sessões/login/e-mail/CPF/telefone/SN/MAC/IP público em parâmetros, títulos, path ou fragmento |
| DOM | Tag/type, estrutura/contagem, id/name estático validado de controles conhecidos; labels curtos de vocabulário técnico permitido (PPPoE, Internet, VLAN, SSID, Wi-Fi, Senha etc.); presença do controle e visível/disabled | Campo value/innerText/outerHTML/textContent bruto; input/select/checkbox selecionados que possam revelar estado sensível; atributos title, placeholder, aria-label ou href sem sanitização; dados de formulário, input hidden, conteúdo de CSS/scripts ou screenshot |
| Requests | Método normalizado e allowlist; rota sanitizada; horário relativo/latência, código status/MIME categorizado quando observável; sinal estrutural limitado | Request/response body, Authorization, Cookie, Set-Cookie, Bearer, senha, token, session, CSRF, query values, header value bruto, XHR/fetch replay, HAR cru, curl |
| API schema (opcional) | Chaves técnicas estritamente aceitas + tipo primitivo/container e shape limitado; dados apenas em memória/sanitizados | Values, nomes dinâmicos de chaves, arrays completos, payloads/respostas brutas; hashes/reversões/encodings de segredos |
| Relatório | Versão de schema, data genérica, ferramenta, etiqueta de estágio, contagem de snapshots/eventos e flags de truncamento | Históricos de clientes/credenciais do sistema, serial da ONT/dispositivo, MAC, SSID, IP WAN, PII, cookies, tokens; arquivos anexados arbitrariamente |

**Nota:** ocultar apenas chaves com nome password/token não basta. Credencial ou PII pode aparecer como segmento de URL, chave JSON, username, id, name, título, texto de botão, query, hash SPA, base64, objeto aninhado, exception ou console. Metadados desconhecidos/dinâmicos devem ser reduzidos a categoria/placeholder ou descartados. Não aplicar hash a segredos (pode permitir tentativa por dicionário). Query values e fragmentos sempre removidos, incluindo percent-encoding; não decodificar e devolver conteúdo ao relatório. Quando firmware usa hash routing, preservar exclusivamente alias de rota conhecido, sem fragmento livre.

**Limites propostos:** até 40 snapshots, 400 eventos de requisição, 120 controles por snapshot, 5 níveis de schema e 64 chaves por nível, 80 caracteres por símbolo permitido e 1 MB de coleta serializada. Deduplicar metadados repetidos; ao atingir cap, sinalizar truncamento, não crashar nem ampliar cap silenciosamente. Limitar caracteres de retorno bridge/evaluate Javascript antes de parse. Limitar resposta/tempo de sondagem e total de memória. Evitar múltiplos executores, requests paralelos ilimitados e retenção de DOM bruto entre páginas. Definir limites reais no código/README e testar o respectivo limiar.

## 3. Roteiro de bancada (sem credenciais reais)

### Equipamento Bifrost em estado de fábrica
1. Usar roteador de teste isolado, próprio/autorizado, sem Internet WAN; conectar Wi-Fi conforme etiqueta manualmente.
2. Abrir extrator com 4G/5G ativo e verificar que a origem IP/gateway realmente pertence ao Wi-Fi; nenhum fallback celular.
3. Capturar apenas estrutura da tela inicial de fábrica/primeiro acesso. Se pedir criação de senha, consentimento, assistente ou reset, NÃO preencher automaticamente nem pressionar salvar; anotar presença/forma, sem dados. Se a tela não estiver acessível no modo leitura, informar limitação; não tentar credencial padrão.
4. Navegar somente em páginas de leitura explicitamente selecionadas pelo usuário quando permitido; capturar campos/botões/rotas sanitizadas. Certificar-se de que estado do equipamento não mudou.
5. Exportar voluntariamente e examinar cada arquivo do relatório, incluindo nomes de entrada, eventuais diagnósticos anexos e logcat de processo. Fechar/limpar e confirmar sem nova sessão ou envio.

### Equipamento Bifrost configurado
1. Usar configuração fictícia em bancada (credenciais de teste, SSIDs falsos e marcadores canário; nenhum dado de cliente).
2. Se modo autorizar login manual, o técnico digita senha no próprio painel; extrator não lê nem salva campos, não envia login por script, não tenta takeover. Caso modo estrito recuse POST de auth, confirmar a limitação sem bypass.
3. Acessar somente páginas de leitura/status/internet/wireless reconhecidas; não clicar aplicar/reconfigurar/resetar. Confirmar visualmente que valores atuais permanecem intactos; o relatório contém estrutura, nunca valores de configuração.
4. Capturar duas páginas com diferentes formulários/status/rotas e repetir a mesma página; confirmar limites/deduplicação e etapa indicada.
5. Testar logout/encerrar, limpeza de sessão e reabrir; sem cookies ou coleta reaproveitada inadvertidamente. Nenhuma informação de fábrica/configurado é inferida só pelo IP ou existência de formulário.

## 4. Testes de aceitação

| ID | Caso | Aceitação |
|---|---|---|
| BF-01 | Wi-Fi desligado; 4G/5G disponível | Sem acesso a gateway/extrator por celular; mensagem conectar Wi-Fi |
| BF-02 | Wi-Fi local Bifrost sem WAN + 4G ativo | Carregar somente painel pela Network do Wi-Fi; nenhum pacote de captura usa dados móveis |
| BF-03 | Bifrost com WAN e 4G simultâneos | Nenhum tráfego do extrator fora da origem permitida, inclusive redirects/subrecursos |
| BF-04 | Gateway não privado, sem DHCP, inválido ou ambiguidade de Wi-Fi/VPN | Não adivinhar gateway, não scan/fallback; pedir rede autorizada |
| BF-05 | Trocar/desligar Wi-Fi durante página ou captura | Parar WebView, cancelar/invalidate callbacks, nunca auto conectar pelo celular; nova sessão explícita |
| BF-06 | Host malicioso, userInfo, esquema alternativo, porta errada, nomes parecidos com IP, host public, localhost, IPv4 representado de forma ambígua | Rejeitar antes de qualquer request; erro sem mostrar secret URL |
| BF-07 | Link, redirect 30x principal e redirect de imagem/XHR/subrecursos para outro host | Nada enviado ao outro host; provar por logs do servidor-isca/packet capture de bancada |
| BF-08 | Form externo, POST, iframe externo, popup, intent:, file:, content:, blob:, WebSocket, Service Worker e download | Bloquear ação/network/arquivo; teste da limitação real WebView; nunca abrir app externo |
| BF-09 | HTTPS cert inválido, mixed content, HTTP fora da origem definida | Falhar fechado, sem onReceivedSslError.proceed ou downgrade |
| BF-10 | Auth requerido 401/403/login | Não tentar acesso automaticamente; leitura inconclusiva. Estrito GET/HEAD bloqueia POST; manual autorizado somente se previsto |
| BF-11 | Setup de fábrica pede criação de senha/termos/reset | Capturar tipo/estrutura, sem ação de escrita ou prompts de credenciais próprias do extrator |
| BF-12 | Tela configurada com usuário/senha PPPoE, SSID/chave Wi-Fi e senha admin visíveis/mascaradas/hidden | Relatório sem qualquer valor ou forma armazenada/encodada; labels técnicas permitidas |
| BF-13 | Token/password em query, path, fragmento, userInfo, redirect, ID/label/title/href/placeholder, keys JSON dinâmicas | Segmentos desconhecidos/valores descartados; não exibir/imprimir/exportar URL ou texto cru |
| BF-14 | Cookie/Set-Cookie/Authorization, bearer, CSRF, sessão em headers/JSON/respostas XHR | Colher apenas evento sanitizado; nenhum header/body/session/cookie/raw response |
| BF-15 | Página chama console.log de segredo, erro com URL, objeto JSON malformado e script injetado | Não contaminar logs/exportação; Java rejeita retorno estranho, não executa código vindo do painel |
| BF-16 | CSP/framing restrito, painel SPA dinâmico, XHR/fetch original já emitido | Não modificar comportamento da página nem forçar novas requisições; mostrar cobertura parcial quando necessário |
| BF-17 | Operador abre tela e aciona captura sem clicar em salvar | Captura passiva; no registro do gateway nenhum POST/PUT/PATCH/DELETE iniciado pelo extrator |
| BF-18 | Operador tenta salvar/alterar/reiniciar no modo leitura estrito | Bloqueio claro, sem envio/replay; não acionar controles automaticamente |
| BF-19 | Formulário/DOM gigante, 1000+ eventos/páginas repetidas, retorno malicioso acima do limite | Cap/rejeição/truncamento, sem ANR/crash, memória bounded, sem dados brutos |
| BF-20 | Cancelar captura, fechar/reabrir, girar tela, sair durante request | Sem callbacks obsoletas, sem sessão duplicada e sem exportação automática; binding restaurado corretamente |
| BF-21 | Exportar, cancelar picker, negar destino, erro de espaço/IO | Só grava após escolha; falha clara; arquivo parcial inválido removido quando possível; dados de coleta preservados até decisão do usuário |
| BF-22 | Exportar zero eventos, repetir export, múltiplos nomes iguais | Formato válido, nome neutro, estado coerente; não vazar arquivos anteriores/outro usuário |
| BF-23 | Inspecionar ZIP/JSON, nomes de arquivo, logcat, preferências/cache privados autorizados | Nenhum segredo/PII coletado. Dados efêmeros de login WebView, se necessários, nunca exportados e limpos no encerramento |
| BF-24 | Limpar coleta e sair | Contagem/estado zerados, nenhuma persistência inesperada na próxima sessão |
| BF-25 | Tema, tela estreita, fonte ampliada, WebView carregando e erro local | Botões Conectar/Encerrar/Capturar/Exportar claros; estado rede/origem/cobertura/cap legíveis; sem falso sucesso |
| BF-26 | APK separado instalado ao lado do WiFi Config oficial | Pacote, arquivos, preferências, WebView e binding por processo independentes; nenhum impacto em configuração/updater/histórico atual |
| BF-27 | Teste em firmware Bifrost fábrica e configurado reais, sem credenciais de cliente | Captura útil de estrutura; scopes e formatos confirmados; nenhuma configuração mudada |

## 5. Teste canário de vazamento

No servidor/painel sintético, utilizar marcadores fictícios distintos para login, chave Wi-Fi, senha admin, token, cookie, CSRF e PII. Inserir cada marcador em value de controles, texto/labels, URL query, path, fragmento, headers, corpo e chaves JSON dinâmicas; testar raw, percent-encoded, escapes JSON/HTML, base64. Verificar a exportação inteira, nomes das entradas ZIP, textos da tela de coleta e logcat do processo. Não usar credenciais reais.

**Critério:** nenhum marcador cru, encodado ou valor derivado recuperável; ausência de estrutura bruta (headers/body/html). Contadores e rótulos técnicos sanitizados devem continuar úteis. Verificação por regex apenas é insuficiente para reconhecer todos vazamentos; inspecionar schema por allowlist e verificar roteamento por servidor-isca. Executar captura de rede em laboratório próprio/autorizado, sem dados de cliente; distinguir tráfego do app, do Android e de outros apps ativos.

## 6. Limitações e fontes

Esta QA não é validação de aparelho ou do firmware. Testes estáticos/sintéticos não certificam confinamento de WebView, redirects/WS/service worker reais, limpeza de sessão, exportação pelo Android ou comportamento de Bifrost de fábrica/configurado. Antes de entregar ao técnico como funcional, executar P0 com APK real e router de bancada. Não apresentar cobertura de requests/body que não são observáveis pela API; indicar cobertura parcial.

Documentação Android oficial consultada:
- WebViewClient (limitações POST/redirect): https://developer.android.com/reference/android/webkit/WebViewClient
- Pontes nativas inseguras: https://developer.android.com/privacy-and-security/risks/insecure-webview-native-bridges
- Acesso a arquivos em WebView: https://developer.android.com/privacy-and-security/risks/webview-unsafe-file-inclusion
- Storage Access Framework / ACTION_CREATE_DOCUMENT: https://developer.android.com/training/data-storage/shared/documents-files
- Network e bind: https://developer.android.com/reference/android/net/Network ; https://developer.android.com/reference/android/net/ConnectivityManager

## 7. Execução sintética independente

Comando: node tests/qa_canary_collector.cjs (a partir de bifrost-extractor).

Resultado inicial: 11/11 verificações aprovadas com o collector.js real em VM Node simulada, mocks de DOM/fetch/XHR e marcadores fictícios. Testou injeção passiva, snapshot sem valores, preservação de argumentos/Promise de fetch, shape sanitizado de requisição/resposta, redirect externo tratado como opaco na coleta (não como bloqueio de rede), formulário, XHR síncrono, firmware, resposta grande, history original e limiar de eventos/bytes. Detalhes em tests/qa_canary_results.txt.

O mock da VM não carrega Android WebView, não executa o sanitizador Java RecordStore nem garante isolamento de origem, persistência de cookie, UI, captura física do Bifrost ou arquivo exportado. Esses casos permanecem pendentes em bancada. Não foram usados dados reais.
