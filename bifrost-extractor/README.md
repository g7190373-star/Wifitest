# Extrator Intelbras W6-1500 — 2.0 (bancada)

APK independente; não substitui o WiFi Config Oficial nem o extrator 1.0. Para analisar o equipamento atual com preset, **não restaure, não edite e não salve configurações**. A coleta começa assim que o painel é aberto. A aplicação não autentica nem envia comandos de configuração por conta própria.

1. Desconecte o cabo WAN do roteador de bancada autorizado; conecte o telefone ao Wi-Fi dele e mantenha a conexão mesmo sem internet. Se necessário desligue os dados móveis.
2. Abra Extrator Intelbras 2 > Conectar. Entre normalmente usando as credenciais administrativas autorizadas (não envie essas credenciais no chat).
3. Abra Dashboard/Sistema (modelo/firmware), Rede > Internet/PPPoE, Wi-Fi (2.4 GHz e 5 GHz), Configurações de rádio (canal), Gerenciamento Remoto. Aguarde cada tela carregar. Mapear tela reforça a captura, inclusive diálogos, sem salvar.
4. Enquanto conectado, use **Exportar scripts estáticos** e confirme. O ZIP é separado do relatório, limitado a arquivos JS estáticos versionados reconhecidos no gateway local; revise antes de compartilhar, porque não podemos garantir que os arquivos servidos pelo equipamento não incluam dados sensíveis. Não exportamos scripts inline, cookies, cabeçalhos de autenticação nem páginas HTML. Se a rede desconectar, reconecte somente se precisar repetir essa etapa.
5. Exporte o JSON após a coleta. A abertura do seletor de arquivos pausa o painel; os registros persistem no aparelho, então a exportação JSON continua disponível sem refazer a navegação. A coleta é sanitizada e não é transmitida automaticamente. Confira antes de compartilhar e apague quando não precisar mais.
6. Para descobrir o contrato exato de gravação, somente em um dispositivo de bancada autorizado e sem configurações de produção a preservar, faça uma operação manual deliberada por vez com dados fictícios: PPPoE, remoto autorizado, canal, Wi-Fi 5 GHz, Wi-Fi 2.4 GHz por último. Observe o sucesso e reabra os dados. Exporte antes de alterar a rede, e novamente após reconectar se necessário. Nunca aplique estas alterações a um preset sem autorização. Queda de rede sem confirmação não prova gravação.

## Melhorias 2.0
- Captura no início do documento, Fetch/XHR, JSON/form, inclusive Request JSON clonado, correlacionando método, caminho, ID, status e esquema de resposta. Observa também navegação SPA e submissões de formulário, sem criar requisições de configuração.
- Dicionário Bifrost derivado da API pública; caminhos /api/v1/device/0 e /api/v1/system/0 preservados, versão de firmware com build opcional. Indicadores técnicos limitados (canal, modo, segurança, estado, actionID), opções permitidas e checkboxes conhecidos. Nenhum conteúdo de credencial, cookie, token, SSID, MAC/SN, IP WAN, texto livre ou corpo bruto coletado para exportação.
- Instantâneos de DOM automáticos após mudanças e navegação, além do botão manual; lista dos nomes de bundles estáticos reconhecidos no JSON e exportação separada opcional dos arquivos estáticos reconhecidos, sem requisições de gravação.
- Limites ampliados e relatório com sanitização nativa independente. A análise deve considerar `truncated`, `limit`, injeção tardia e respostas sem corpo. O coletor não é proxy; não captura integralmente WebSockets, workers, iframes, scripts inline/dinâmicos, dados binários ou criptografia. Os campos desconhecidos podem ser mascarados para proteger informações privadas. Não há promessa de compatibilidade definitiva até a validação física.

API oficial da linha WiForce/WiFiber: https://guiasmanuais.intelbras.com.br/bifrost/api_spec_bifrost/dist/
Manual: https://manual-bifrost.intelbras.com.br/bifrost_2.html
Changelog: https://manual-bifrost.intelbras.com.br/ChangeLogW6-1500.html
