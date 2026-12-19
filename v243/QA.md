# WiFi Config 2.0.43 — diagnóstico inteligente: viabilidade e QA

Escopo: diagnóstico passivo/de leitura na rede Wi-Fi atual, sem iniciar ou modificar configurações. Análise de código, não teste físico. Modelos reais: TP-Link XX530V (AX3000 ONT), TP-Link XC220-G3 (AC1200 / Wi-Fi 5 ONT), Huawei AX2 WS7001 (roteador Wi-Fi 6).

## Evidências existentes por equipamento

| Equipamento | Evidência encontrada na base | Pode afirmar | Não pode afirmar |
|---|---|---|---|
| XX530V | integration/v240/MainActivity.java L109/111: verifyReload/verifyWanReadback reabrem tela Internet e comparam login, senha e VLAN 15/0 com a instalação atual; pageReady L82 reconhece campos PPPoE/Salvar | Em um fluxo de salvamento real, se readback correspondente e atual: parâmetros conferidos. Em diagnóstico independente: modelo/painel e presença de campos, quando comprovados | PPPoE conectado, autenticação do provedor, falha de credencial ou Internet. Não há campo/API de status WAN validado na base |
| XC220-G3 | integration/v240/XcActivity.java L91 verifyAutoRetry(kind=wan): compara usuário, VLAN 15 e prioridade 0; L96 pollWanSave: ack explícito/transport-only; reabertura alternativa | Perfil enviado/usuário e VLAN conferidos conforme prova da instalação atual | Senha PPPoE conferida (leitura alternativa não compara senha), sessão autenticada, Internet. POST 2xx sozinho não confirma persistência |
| Huawei AX2 WS7001 | source/v239/HuaweiActivity.java L67 LOGIN_PROBE_221: GET autenticado /api/ntwk/wan com esquema reconhecido; L193 inspectWan: inventário sanitizado AccessType, WanType, ConnectionType, ServiceList, IsDefault, IsConfigured, Enable, hasUsername; L145 full147AfterWan e L33 hwChecks224: login coincide e VLAN desligada após save | Com sessão já autorizada, GET fresco e perfil único AccessType=Ethernet, WanType=ConnectionType=PPP_Routed, token INTERNET em ServiceList, IsDefault===1, IsConfigured===1, Enable===true e usuário não vazio: "Perfil PPPoE configurado (sessão não confirmada)" | Conexão PPPoE ativa, credencial válida, sinal óptico ou Internet. Schema ausente, login não autenticado, perfil ambíguo ou firmware diferente: não confirmado |

Campo de login visível, valor de senha mascarada, HTTP 200, existência de gateway, acesso administrativo e histórico de instalação são evidências diferentes. Nem valor preenchido, nem formulário visível provam persistência ou autenticação PPPoE. Histórico não contém status WAN.

**Decisão sugerida:** v2.0.43 usa "PPPoE: Não confirmado" por padrão; opcionalmente confirma a configuração do perfil Huawei somente sob prova de leitura real. O status da sessão PPPoE depende de futura validação de firmware. Não atribuir problema ao provedor/senha com base só na falta de Internet.

## Diagnóstico de rede — requisitos P0

### Seleção e isolamento da rede
- Capturar a instância android.net.Network do Wi-Fi real, não o default genérico (que pode ser celular). Excluir VPN em vez de misturar seus transportes. Se houver vários Wi-Fi e não for possível determinar a rede alvo seguramente, solicitar reconexão ou retornar inconclusivo. Não usar fallback celular.
- Usar ConnectivityManager.getNetworkCapabilities(network), getLinkProperties(network); para rede externa e DNS, network.openConnection(...), network.getAllByName(...) ou DnsResolver.query(network,...) quando disponível. Abrir TCP direto via network.getSocketFactory().
- Não usar URL.openConnection(), InetAddress.getAllByName() padrão, getActiveNetwork() isoladamente como prova, nem bindProcessToNetwork() no diagnóstico. Não alterar VPN, Wi-Fi, dados móveis, DNS, rota, credencial ou configuração do aparelho. O configurador é dono do binding.
- Vincular resultado à rede/gateway e geração do teste. Troca/perda de Wi-Fi, novo DHCP/gateway ou Activity destruída invalida testes antigos. Cancelar/concluir com "rede mudou; repita". Evitar callback tardia após Fechar/Cancelar.
- Timeouts por operação e prazo total previsível, sem bloquear UI; fechar conexão no cancelamento. DNS bloqueante pode não responder ao interrupt: desconsiderar retorno vencido, usar executor limitado/cancelamento e não anunciar falso 100%. Teste começa somente por ação autorizada.

### Estados independentes / sem inferência excessiva

| Etapa | Evidência e saída aceitável |
|---|---|
| Wi-Fi | Network Wi-Fi presente e utilizável; se só celular, "Wi-Fi não conectado". Não afirmar "sem internet" quando Wi-Fi desconectado |
| IP local | Endereço de LinkProperties.getLinkAddresses(); distinguir IPv4 válido, DHCP aguardando, endereço link-local e somente IPv6. Não supor 192.168.1.x/3.x |
| Gateway | Rota padrão IPv4 presente = "Gateway identificado", não "gateway responde". TCP/HTTP local pela Network alvo pode comprovar alcance ao serviço; timeout/ICMP bloqueado = "sem resposta neste teste", não gateway quebrado. Se só IPv6, dizer IPv4 indisponível sem invalidar conectividade IPv6 |
| Painel | TCP/HTTP resposta do IP local, 401/403 ou página de login pode confirmar serviço acessível, restrita à origem local. Identificação de modelo exige evidências únicas; HTML genérico ou terceiro não confirma modelo. Se porta diferente/certificado não confiável, acesso não confirmado; não forçar TLS/login |
| DNS | Servidores em getDnsServers não provam funcionamento. Resolução de host conhecido pela mesma Network informa nome resolvido/não resolvido; cache possível. Não diagnosticar DNS quebrado por um domínio/timeout |
| Internet | HTTPS para destino público fixo, resposta esperada via mesma Network; limite de resposta, sem segredos/redirects arbitrários. Sucesso comprova alcance ao destino testado, não todos serviços. NET_CAPABILITY_VALIDATED = evidência do último teste Android; INTERNET = configuração, não conexão real. Falha DNS/HTTPS/porta filtrada/endpoint fora do ar/timeout = Internet não confirmada neste teste |
| Captive portal | NET_CAPABILITY_CAPTIVE_PORTAL indica portal visto na última sondagem Android. Resposta divergente/redirect de probe esperado sugere "Possível portal/interceptação", não login necessário sem evidência. Não seguir login nem enviar dados |
| PPPoE | Não confirmado, ou perfil configurado se leitura nova/modelo/auth/prova exata conforme seção anterior. Nunca exibir Conectado só porque IP/Wi-Fi/Internet funcionou (pode haver DHCP, bridge, outro upstream) |

Se testar Internet diretamente, requisitar serviço HTTPS de pequena resposta sem dados do cliente; não interpretar updater, rate limit ou status do GitHub como prova única de falta de Internet. Se resolver nome falhar, não afirmar que a rota Internet foi testada; se HTTPS falhar mas DNS resolver, descreva "Nome resolvido / acesso externo não confirmado". Resultados valem em um instante e uma rede específica.

## Integração segura com painel

- O dashboard v2.0.42 (update-integration/v242/EquipmentActivity.java) contém detector oculto com WebView, monitorWifi, checkProbe e stopProbe. Usa binding global durante fingerprint e pode abrir Activity de equipamento após duas correspondências. Suspender probe antes do diagnóstico e invalidar detectEpoch. Guard de diagnóstico aberto em monitor/checkProbe/openModel evita callback agendada trocar a tela sobre os resultados. Retomar monitoramento normal após sair. Nunca reutilizar binding global só para diagnóstico.
- Se usar informação de modelo obtida pelo detector, revalidar instância Network, gateway, atualidade e origem; fingerprint do painel antigo em cache não é evidência. Não escolher modelo só pelo IP (TP-Link usa 192.168.1.1 em mais de um modelo e Huawei frequentemente 192.168.3.1); HTML dinâmico/SPA pode não fornecer identidade sem WebView; "modelo não identificado" é válido.
- Limitar acesso ao gateway IPv4 atual/privado permitido, portas previstas; não navegar URI arbitrária, não seguir redirects externos do painel, não executar JS ativo em UI de diagnóstico. Sondagem somente GET/HEAD e leitura limitada. Página error/login comprova reachability, não credencial/perfil/Internet.
- Não usar pollLogin (XX530V pode avançar login e assumir sessão), autoNavigate, applyAuto (XC), full147AfterWan, directWrite, autoWan (Huawei) ou qualquer comando que preencha/clique Salvar, aceite conflito, altere VLAN, acesso remoto, canal, Wi-Fi ou credenciais. Não copiar/guardar senhas/usernames em diagnóstico, logs ou relatório.
- Não iniciar login na abertura do diagnóstico. Se futuramente for solicitada verificação PPPoE autenticada, separar ação voluntária em equipamento reconhecido, leitura GET exata em sessão já autorizada e sem takeover; não navegar/clicar painel compartilhado com configuração em andamento. Preferir não oferecer PPPoE autenticado na primeira versão até teste de firmware.
- Não iniciar acesso intrusivo durante instalação ativa/pausada, updater baixando/solicitando instalação ou credenciais em uso. Ver UpdateManager.isBusy() e guard de foco/foreground existentes. Não cancelar configuração para iniciar diagnóstico.
- Sem acessar rotas/API de outras marcas/firmwares presumidos. Modelos não suportados ficam sem identificação sem erro fatal. Sem teste de fibra/LOS/sinal óptico (nenhum sensor/valor validado para os três).

## UX mínima
- Cabeçalho "Diagnóstico inteligente"; estados reais: Analisando, Confirmado, Atenção, Não confirmado, Não testado, Cancelado. Não usar verde para item não verificado nem vermelho para PPPoE não confirmado.
- Indicar Wi-Fi avaliado pelo nome se obtido com permissões existentes, sem solicitar localização só para rótulo; alternativa "Rede Wi-Fi atual". Explicitar que dados móveis não são usados.
- Exemplos de síntese: "Wi-Fi conectado e painel acessível; internet não confirmada nessa rede. Isso pode ser esperado durante a configuração"; "O aparelho não recebeu IPv4 do Wi-Fi. Reconecte e repita"; "Rede pode exigir login"; "Internet confirmada no destino testado. PPPoE não confirmado".
- Durante execução oferecer "Cancelar"; ao concluir "Testar novamente" e "Fechar". Cancelamento preserva resultados anteriores apenas se explicitamente antigos; nunca pintar etapas incompletas como sucesso.
- Nenhum erro bloqueia acesso aos cartões XX530V/XC220/Huawei, histórico ou atualização. Não abrir equipamento/configurador automaticamente como resultado do diagnóstico.

## Testes de aceitação e regressão

| ID | Cenário | Resultado obrigatório |
|---|---|---|
| DG-01 | Wi-Fi desligado, dados móveis Internet OK | Wi-Fi ausente; Internet do Wi-Fi não testada. Nenhum teste usa celular |
| DG-02 | Wi-Fi ONT sem Internet + dados móveis ativos com Internet OK; default Android celular | Alvo Wi-Fi; gateway/painel pode responder; DNS/Internet não confirmados no Wi-Fi. Sem falso verde por celular |
| DG-03 | Wi-Fi com Internet OK, dados móveis desligados | Rede, IP/gateway e acesso externo confirmáveis por evidências |
| DG-04 | ONT sem Internet e dados móveis desligados | Diagnóstico local não depende de Internet; app segue funcional |
| DG-05 | Gateway conhecido, TCP/HTTP bloqueado, Wi-Fi com Internet | Gateway identificado, resposta local/painel não confirmados; Internet separada |
| DG-06 | Wi-Fi associado mas sem IPv4 (DHCP aguardando/link-local) | IP/gateway IPv4 não obtidos; não inferir PPPoE/sinal |
| DG-07 | IPv6-only, Internet IPv6 disponível | Não acusar Internet fora do ar só por IPv4 ausente; painel IPv4 não confirmado |
| DG-08 | Gateway muda, rota ausente ou privada diferente | Não chutar IP/modelo; rede alvo revalidada |
| DG-09 | DNS configurado mas consulta Wi-Fi falha; DNS celular funciona | Resolução não confirmada sem fallback; não culpar PPPoE |
| DG-10 | DNS Wi-Fi resolve; HTTPS externo timeout/SSL inválido | DNS e Internet distintos; SSL mantém validação |
| DG-11 | HTTPS acessível; Android ainda não VALIDATED | Evidência de teste ao destino, não todos serviços |
| DG-12 | Android VALIDATED antigo, probe HTTPS falha após queda | Bit antigo não prova acesso fresco; explicar teste externo não confirmou |
| DG-13 | Captive portal Android detectado + redirect externo | Portal separado; não abrir/pedir login automático; sem Internet OK |
| DG-14 | Walled garden/DNS resolve, 302 inesperado ou HTTP 200 com login no endpoint | Possível portal/acesso externo não confirmado; sem sucesso sem conteúdo esperado |
| DG-15 | Router local responde 401/403/login | Painel acessível/requer login, não autenticado. Sem senha solicitada automaticamente |
| DG-16 | Gateway responde HTML de marca não suportada/fingerprint ambíguo | Sem modelo confirmado; não iniciar configuração |
| DG-17 | XX530V real: formulário PPPoE preenchido, sem conexão provedor | Não rotular PPPoE autenticado; salvo só com readback atual |
| DG-18 | XC220 real: usuário/VLAN 15/0 conferidos, senha mascarada; sem auth | Não afirmar senha conferida ou PPPoE ativo |
| DG-19 | Huawei autorizado GET /api/ntwk/wan com perfil único exato/configurado/habilitado/usuário presente | Se implementado: perfil configured, sessão não confirmada. Sem valor username/senha exposto |
| DG-20 | Huawei 401, JSON inválido, múltiplos perfis, schema/firmware desconhecido | Não confirmado; sem retry com credencial/POST |
| DG-21 | Histórico/sessão cacheado de dispositivo anterior com mesmo gateway | Não reutilizar evidência de outra Network/sessão |
| DG-22 | Iniciar diagnóstico com probe oculto em curso | Suspender/invalidate probe; sem trocar tela sobre diálogo; binding anterior restaurado pelo dono do probe |
| DG-23 | Trocar Wi-Fi/desligar/reconectar durante teste; IP muda mesmo nome | Cancelar/inconclusivo e repetir, sem callback atrasada |
| DG-24 | Cancelar durante DNS/HTTP bloqueado; sair/girar tela | Sem alteração rede/configuração, callback obsoleta ou UI travada |
| DG-25 | Repetir botão/fechar/reabrir rápido | Uma execução por vez; não acumular threads/conexões; geração válida |
| DG-26 | VPN ou múltiplas Wi-Fi | Somente Network selecionada; ambiguidade não gera falso resultado; não desativar VPN |
| DG-27 | Captura tráfego na ONT durante diagnóstico | Só leitura local+sondagem externa via mesma Network, sem POST/login/takeover/tokens/dados cliente |
| DG-28 | Configuração ativa/pausada ou digitando dados | Não abrir diagnóstico intrusivo/navegar painel/mudar binding; configuração permanece |
| DG-29 | Updater em consulta/instalação e diagnóstico | Nenhum conflito diálogos/rota/binding; updater usa Network validada independente quando permitido |
| DG-30 | Diagnóstico antes/depois de configurar XX530V, XC220 e Huawei AX2 | Fluxos anteriores, login admin, PPPoE/VLAN, Wi-Fi, progresso/reconexão/histórico sem regressão |
| DG-31 | Tema claro/escuro, fonte ampliada, telas estreitas, cancelamento | Legibilidade/rótulos claros/botões funcionais sem recortes |
| DG-32 | SSID indisponível, Android versão mínima e recente | Continuar sem SSID, não pedir localização/scan desnecessário; APIs por versão |

Testes de rede concorrente, tráfego, reconexão, captive portal e equipamentos reais exigem aparelho/roteadores de laboratório. Inspeção e simulação não validam o Wi-Fi do técnico.

## Fontes oficiais consultadas
- https://developer.android.com/reference/android/net/NetworkCapabilities (INTERNET/VALIDATED/CAPTIVE_PORTAL)
- https://developer.android.com/reference/android/net/Network (getAllByName/openConnection/getSocketFactory)
- https://developer.android.com/reference/android/net/LinkProperties (getLinkAddresses/getDnsServers/getRoutes)
- https://developer.android.com/reference/android/net/ConnectivityManager#bindProcessToNetwork(android.net.Network) (binding global e sockets bound)
