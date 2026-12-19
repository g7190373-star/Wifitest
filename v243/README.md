# Wi-Fi Config Oficial 2.0.43 — Diagnóstico inteligente

Mantém o aplicativo oficial `br.com.wificonfig.stable`, versionCode 93, certificado permanente e canal de atualizações da versão anterior.

O novo diagnóstico é iniciado explicitamente na tela de seleção de equipamentos. Ele é somente leitura; não altera configurações, credenciais, rede, canais ou histórico. Consultas de conectividade usam a rede Wi-Fi selecionada por Android, nunca a conexão móvel ou VPN como substituto. O teste de internet é opcional e faz consulta DNS e HTTPS a um destino público fixo, sem enviar senhas, SSID, dados de configuração ou relatórios.

Resultados representam evidências de cada etapa: dados locais, gateway/painel, DNS, internet e indicadores do sistema. Ausência de resposta não comprova falha do roteador; uma resposta TCP não comprova autenticação do painel; acesso via HTTPS não comprova que o PPPoE está autenticado. Sem estado WAN explícito e validado para o firmware, o estado PPPoE não é confirmado. Não são realizadas alterações de autenticação, roteamento ou configuração.

Testar em equipamento real, inclusive com Wi-Fi sem internet e dados móveis ativos, antes de depender do resultado em campo. O instalador Android continua a exigir a confirmação do usuário para atualização.
