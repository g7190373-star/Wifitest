# Intelbras W6-1500 — Protocolo de validação do extrator

## 1. Bancada e privacidade

- Usar um roteador próprio/autorizado de bancada, desconectado da WAN e de clientes.
- Não realizar reset de equipamento em uso. Não mudar senha administrativa real para fins do teste.
- Usar valores fictícios para os campos de PPPoE, Wi-Fi e nomes durante uma operação de teste controlada, quando o firmware aceitar: `V2PPPOE_USER_7943`, `V2PPPOE_PASS_7943`, `V2WIFI_SSID_7943`, `V2WIFI_PASS_7943`. Não usar senha pessoal ou de assinante. Logo após teste, restaurar valores pretendidos.
- Os valores acima são canários públicos de teste, não senhas para uso real. Não compartilhar senhas admin, cookie/token/CSRF, PPPoE real, SSID de cliente, MAC/SN completo nem logs brutos.
- Conectar celular à rede do equipamento mesmo quando a conexão não tiver Internet; desativar temporariamente os dados móveis, se necessário.
- Anotar modelo exato, revisão de hardware, versão do firmware e versão Android/WebView; não fotografar etiquetas com códigos/identificadores completos.

## 2. Sessão de captura (uma navegação controlada)

1. Abrir o extrator e iniciar captura passiva antes de carregar o painel.
2. Identificar gateway na interface Wi-Fi. Confirmar o modelo exibido pelo painel (não basta endereço IP, marca ou SSID).
3. Entrar no painel com autorização e completar o fluxo normal de primeiro acesso, se necessário. Não exportar credenciais.
4. PPPoE: abrir o menu Internet, selecionar o modo PPPoE, preencher valores fictícios, salvar e retornar para verificar o que persistiu. Não exigir autenticação real.
5. Wi-Fi: registrar estado de rede unificada/Smart Connect; acessar as opções de ambas as bandas; validar os nomes dos controles e modo de segurança.
6. Canal 2.4 GHz: registrar posição do seletor, canal 6, estado antes de salvar e resposta. Não mudar a banda usada para conexão antes das outras etapas.
7. Administração remota: **consultar** opções de acesso remoto; não habilitar exposição WAN sem aprovação explícita e critérios da política do operador.
8. Por último, salvar as alterações de Wi-Fi que afetam a banda de conexão. Caso desconecte, reconectar manualmente à rede nova, reabrir extrator se necessário e revisar os dados persistidos.
9. Exportar relatório sanitizado por ação explícita. Verificar os nomes dos arquivos e compartilhar apenas o relatório final, não dumps de rede.

## 3. Cobertura mínima (não equivale a automação aprovada)

- [ ] Modelo/revisão/firmware confirmados, ou campo marcado não identificado.
- [ ] Fluxo de login ou configuração inicial com evento capturado antes da ação.
- [ ] PPPoE: campos, ação de salvar, esquema e estado da resposta, leitura depois.
- [ ] Wi-Fi 2.4GHz e 5GHz: paginação/rotas, IDs dos elementos, estados de rede unificada.
- [ ] Canal 2.4GHz: opção do canal 6, salvamento e leitura.
- [ ] Gestão remota: navegação e opções observadas, sem ativação não autorizada.
- [ ] Requisição e resposta correlacionadas por identificador efêmero; ausência/limite explicitado.
- [ ] Reacesso e nova leitura após queda (se houver).
- [ ] Campos desconhecidos/mascarados registrados como lacunas, não interpretados como valores reais.
- [ ] Relatório sem segredo efetivo; exigir teste de canários no dispositivo e lint offline.

## 4. Aceitação do perfil (fase posterior ao extrator)

| Cenário | Resultado esperado |
| --- | --- |
| W6-1500 com firmware verificado | Perfil habilitado somente após identificação positiva |
| Outros modelos (TP-Link, Huawei ou Intelbras diferente) | Bloqueio, nenhum comando |
| Senha admin incorreta | Solicita correção, sem loop/brute force |
| Fluxo wizard inicial | Detecta wizard e segue configuração normal |
| Gateway alterado | Descoberta na interface Wi-Fi sem presumir IP fixo |
| Sem WAN/internet | Painel local funciona |
| PPPoE salvo, sessão não autenticada | Persistência da configuração indicada, não "conectado" |
| Wi-Fi unificado e separado | Perfil respeita configuração da banda |
| Save rejeitado | Estado falha e etapa explícita |
| Desconexão antes da resposta | Confirmação pendente, jamais sucesso presumido |
| Reentrada e reinicialização autorizada | Leitura confirma persistência |
| Logs com canários fictícios | Zero ocorrência dos canários no relatório |
| Falha de coleta, limites ou eventos não instrumentados | Marcados como lacuna; relatório não afirma cobertura total |

## 5. Auditoria local

`python3 validate_capture.py --self-test`

`python3 validate_capture.py captura.zip`

O lint rejeita canários, campos brutos comuns, MACs completos, query/fragmento em campos de URL e arquivos não auditáveis. É um alarme complementar; **não prova anonimização integral**, nem substitui validação do sanitizador nativo, revisão da instrumentação ou teste físico. Os relatórios não são enviados automaticamente.
