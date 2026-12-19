# WiFi Config 2.0.42 — revisão de produto e aceitação do atualizador

## Escopo
Feed HTTPS fixo: https://raw.githubusercontent.com/g7190373-star/Wifitest/wifi-updates/latest.json

Objetivo: disponibilizar atualizações voluntárias da linha oficial do WiFi Config, mantendo a automação local e o histórico utilizáveis quando não houver Internet. Este documento é uma proposta de requisitos/checklist; nenhum caso de instalação física foi executado pelo agente de melhorias.

## Requisitos P0 — não liberar sem cumprir

### 1. Rede local e funcionamento offline
O WiFi Config vincula o processo a redes locais de ONT/roteadores. A documentação Android explica que esse vínculo afeta novos sockets e resolução de nomes. Portanto:
- Não trocar nem limpar a vinculação global para consultar o feed; não interferir em WebViews/requests de configuração.
- Selecionar uma rede com Internet validada e abrir conexão nela explicitamente (Network.openConnection); se não for possível, adiar a checagem sem travar o app. Revalidar rede ou falhar com segurança se ela desaparecer durante download.
- Checagem automática não bloqueante e com frequência limitada, opcional se o escopo for somente manual; permitir nova tentativa manual. Todos os caminhos de rede devem ter timeout e limites de bytes.
- Falha offline/TLS/DNS/servidor não equivale a aplicativo atualizado. Não mostrar erro modal ao técnico durante instalação de roteador.
- Verificação/download não pode cancelar configurações, trocar tela/modelo ou inutilizar o histórico. Instalação do APK só por ação expressa, fora de fluxo de configuração/retomada.

### 2. Cadeia de confiança e feed
- Feed somente na URL fixa, HTTPS com validação normal do Android. Não reutilizar lógica de certificado insegura do painel local de roteadores.
- APK somente a partir de origem permitida, com validação de cada redirecionamento HTTPS e destino. Para URLs raw, restringir ao repositório/branch de atualizações quando o desenho permitir. Se usar GitHub Release, permitir apenas rotas/origens esperadas para a própria release; evitar redirecionamentos arbitrários.
- Contrato JSON de versão publicado e validado: schema conhecido; campos obrigatórios presentes e tipos corretos; versionCode positivo e compatível, versionName apresentável; URL APK, hash SHA-256 de 64 hex, tamanho limitado e, opcionalmente, notas curtas em texto simples. Rejeitar formatos/valores inconsistentes.
- Comparar por versionCode do PackageManager, não por texto de versão. Ex.: 2.0.100 deve superar 2.0.99. Se a versão remota for igual ou menor, não baixar/apresentar downgrade. Se o feed estiver ausente/inválido, preservar a versão local.
- Arquivo completo em cache privado, hash acompanhado durante leitura, limitação de bytes e espaço em disco. Não disponibilizar arquivo parcial; descarte após erro. Renomeação para APK final apenas depois de validações, sem usar nome de arquivo arbitrário do feed/caminho externo.
- Conferir packageName esperado, versionCode anunciado/maior que instalado, certificado(s) de assinatura compatíveis com o APK instalado e versão mínima do Android quando aplicável. Usar APIs apropriadas ao nível Android (SigningInfo a partir de 28, fallback para anterior). O instalador Android faz a validação final. Hash no próprio feed protege integridade, não é substituto para assinatura: um atacante do feed pode alterar hash e conteúdo juntos.
- Se app antigo usa assinatura diferente, não recorrer a desinstalar ou tentar instalar como app distinto. Mostrar incompatibilidade de atualização e instruir preservar os registros/consultar desenvolvedor.
- Não enviar dados de cliente, login PPPoE, SN, senhas, credenciais administrativas, histórico, diagnóstico, token ou identificador de aparelho ao GitHub. Requisição anônima e sem segredos na URL/APK.
- Se disponibilizar APK por content URI, limitar FileProvider ao diretório específico de updates, leitura temporária e não exportado. Não expor raiz dos dados ou históricos.

### 3. UX / autorização
- Exibir versão instalada e situação de checagem: verificando; atualizado (somente após feed válido sem versão mais nova); atualização disponível; indisponível offline; falha de verificação; baixando; integridade não confirmada; pronto para instalar.
- Quando disponível, exibir versão nova, notas (se fornecidas) e tamanho conhecido; escolha entre baixar e agora não. Não iniciar download pesando dados móveis silenciosamente; se necessário, avisar que usa a conexão disponível.
- Progresso real de download quando tamanho conhecido e estado indeterminado se não houver tamanho confiável. Evitar 100% "Instalado"; 100% significa arquivo recebido, seguido de verificação.
- Não abrir automaticamente o instalador em segundo plano. Ação "Instalar atualização" apenas após validação. Restaurar escolha ao voltar da tela de permissão quando Android 8+ não permite instalação por essa fonte. Não pedir permissão antes da intenção do usuário.
- Deixar o Android confirmar a instalação. Em caso de cancelamento, manter o app anterior/histórico e permitir tentar novamente; só considerar instalada verificando versão local ao reabrir.
- Sem empurrar atualização durante configuração ou digitação; não bloquear uso por feed ou impor reinício. Se modal de aviso existir, é dispensável e fora da configuração ativa.
- Erros sem informações técnicas sensíveis. Texto sugerido: "Não foi possível verificar agora. Conecte-se à Internet e tente novamente."; "A atualização não pôde ser validada. Sua versão atual foi preservada."; "Esta versão não pode atualizar a instalação atual. Seus registros continuam aqui.".

### 4. Publicação e manutenção
- Feed e APK precisam ser acessíveis sem login ou token; uma branch de repositório privado não é um feed público independente. Não mudar visibilidade de repositório com código/histórico/artefatos privados sem autorização e revisão. Checar somente metadados/arquivos públicos ou propriedades do APK, sem abrir segredos.
- Gate da publicação: APK oficial sem credenciais embutidas, chave de assinatura permanente e privada; certificado e sha256 públicos se necessário. Nunca publicar keystore/password/token nem incluir credenciais locais do provedor em APK para distribuição pública.
- Publicar APK versionado e imutável antes do JSON; testar download público e hashes, packageName, versionCode, versão, certificado com ferramentas oficiais (apksigner/aapt ou equivalentes). Atualizar latest.json somente após smoke test/presença do arquivo. Não substituir arquivo no mesmo caminho de versão.
- Proteção de branch e permissões mínimas de publicação. Não registrar chaves de assinatura em log nem enviar ao feed. Evitar APK de build de teste assinado diferente no feed estável.
- Evitar usar link que expira, como artifact autenticado do Actions. Verificar origem pública por acesso anônimo externo. Se apontar para URL de GitHub Release, validar redirecionamentos esperados.
- Para futuras reversões, parar de anunciar uma versão problemática sem downgrades automáticos; publicar fix com versionCode superior. Não falsear feed com código menor como se fosse atualização.
- Planejar registro no Android Developer Console para distribuição exclusiva fora do Play, em particular antes da ampliação de verificação global em 2027. FAQ oficial esclarece que sideload direto não é alcançado pela primeira etapa de 30/09/2026 (lojas participantes específicas); não confundir isso com isenção permanente.

## Cenários de versões

- 2.0.42: é a primeira versão com atualizador. Para passar de 2.0.41 Oficial a 2.0.42, baixar e instalar manualmente UMA vez (mesmo applicationId, assinatura oficial e versionCode maior), preservar histórico. A partir dela, as próximas versões podem usar o feed.
- 2.0.39 e versões de teste com certificados diferentes: o Android não permite atualização in-place com a assinatura nova. Verificar certificado de cada APK anterior em vez de supor compatibilidade. Não prometer recuperação do histórico nem desinstalar para contornar assinatura. O histórico salvo localmente substituído por desinstalação pode se perder.
- Instalação 2.0.42 com feed apontando 2.0.42: informar já atualizado, sem loop/re-download.
- Instalação 2.0.42 com feed futuro 2.0.43 válido: oferecer atualização voluntária. Simular com servidor de teste ou fixture; nunca publicar versão fake na URL de produção.
- Instalação com código maior que feed por atraso/cache/reversão: não oferecer downgrade; retornar atualizado ou informar que a versão instalada é superior à disponível no canal, sem encorajar troca.

## Testes de aceitação — matriz

| ID | Teste | Resultado obrigatório | Prioridade |
|---|---|---|---|
| AT-01 | 2.0.42 e feed válido da própria 2.0.42 | Atualizado; sem baixar, sem prompt | P0 |
| AT-02 | Feed com versionCode superior e APK oficial válido | Mostrar versão e opção; baixar só após confirmação | P0 |
| AT-03 | Feed inferior, 2.0.100 vs 2.0.99, versionName enganoso | Comparação numérica; sem downgrade | P0 |
| AT-04 | Abrir app offline (WiFi+dados desligados) | App configurador e histórico funcionam; checagem informa indisponível, não atualizado | P0 |
| AT-05 | ONT sem Internet + celular com dados disponíveis | Update usa rede Internet explicitamente ou adia; configuração não perde binding | P0 |
| AT-06 | ONT sem Internet e sem dados; portal cativo; DNS lento | Sem bloqueio, timeout controlado e nova tentativa | P0 |
| AT-07 | Rede de dados durante download muda/desconecta | Sem APK parcial instalável; erro claro, nova tentativa | P0 |
| AT-08 | Configuração a correr e checagem detecta nova versão | Sem modal disruptivo e sem instalar/trocar rede; técnico termina fluxo | P0 |
| AT-09 | Feed retorna HTTP 404/500/rate limit, HTML ou vazio | Sem crash/sem falso "atualizado"; oferecer tentar novamente | P0 |
| AT-10 | Campo ausente/tipo errado, versionCode negativo/excedente, JSON gigante | Rejeitar sem download e sem travar | P0 |
| AT-11 | Feed/API HTTPS certificado inválido, redireciona para HTTP/origem fora da allowlist | Rejeitar sem flexibilizar SSL | P0 |
| AT-12 | Feed aponta APK com hash divergente | Interromper, remover/quarentenar arquivo, não abrir instalador | P0 |
| AT-13 | Hash correto, APK não é pacote WiFi Config | Rejeitar mesmo com hash válido | P0 |
| AT-14 | Hash correto, mesmo pacote, assinatura diferente | Rejeitar; preservar versão local e histórico | P0 |
| AT-15 | Hash correto, mesmo pacote/signer, manifest versionCode menor ou diferente do feed | Rejeitar downgrade/inconsistência | P0 |
| AT-16 | Espaço insuficiente, tamanho fora do limite, download truncado | Erro claro, não instalar, limpar parcial | P0 |
| AT-17 | Permissão de fontes desconhecidas negada ou restrição administrativa | Não forçar autorização; instrução informativa; voltar/cancelar sem perda | P0 |
| AT-18 | Permissão concedida e usuário cancela confirmação do instalador | App anterior e histórico preservados; não exibir instalado | P0 |
| AT-19 | APK oficial 2.0.41 → 2.0.42 manual; dados prévios de teste | Instalação in-place; versão nova; histórico e preferências preservados | P0 |
| AT-20 | 2.0.42 → 2.0.43 por feed simulado; dados prévios de teste | Instalação in-place; histórico e preferências preservados; reabrir detecta versão correta | P0 |
| AT-21 | APK de teste com assinatura incompatível → linha oficial | Android bloqueia; não sugerir apagar dados nem promessa de migração | P0 |
| AT-22 | Abrir/fechar diálogo, voltar, girar tela ou deixar app em background durante checagem/download | Sem callback inválido, crash, download duplicado, ou prompt tardio durante configuração | P1 |
| AT-23 | Acionar Verificar múltiplas vezes | Uma operação de cada vez; controles restaurados | P1 |
| AT-24 | Teste claro/escuro, fonte ampliada, tela estreita e leitura | Próxima ação e estados compreensíveis; nenhum texto sobreposto às barras do SO | P1 |
| AT-25 | APK pronto, reabrir app e limpar cache | Não instalar arquivo não verificado; sem reaproveitar parcial/stale como válido | P0 |
| AT-26 | Inspecionar tráfego/URLs, arquivo público e manifesto | HTTPS; nenhum segredo em feed, tráfego ou asset público; FileProvider limitado quando usado | P0 |
| AT-27 | Publicação de APK e JSON com acesso anônimo em ordem inversa simulada | Feed nunca aponta arquivo indisponível; publicar APK antes do JSON | P0 |
| AT-28 | Android 8 (se suportado), 10/12, 13+, 15/16 em aparelhos reais/emulador | Permissão, leitura de signer, URI e instalação válidas; não alterar escopo de permissões antigas | P0 |
| AT-29 | Repetir configuração com cada modelo de equipamento depois da atualização | Fluxos anteriores sem regressão; sem interferência do atualizador | P0 |

### Métricas e critérios de encerramento
Para chamar "funcional" em produção: passar todos P0, compilar/sinalizar APK oficial no pipeline, validar sha256 pública e assinatura, manter regressão de testes já existente dos três equipamentos e executar ao menos o upgrade físico no modelo Android utilizado pelo técnico. Testes de fixtures/static não comprovam instalação, rede simultânea ou preservação dos dados no dispositivo.

## Referências oficiais (consultadas)
- Android Networking: https://developer.android.com/reference/android/net/ConnectivityManager#bindProcessToNetwork(android.net.Network)
- Network.openConnection: https://developer.android.com/reference/android/net/Network#openConnection(java.net.URL)
- Versões: https://developer.android.com/studio/publish/versioning?hl=pt-br
- Assinatura: https://developer.android.com/studio/publish/app-signing
- Permissões de instalação: https://developer.android.com/reference/android/content/pm/PackageManager#canRequestPackageInstalls()
- Identidade de pacote e SigningInfo: https://developer.android.com/reference/android/content/pm/PackageInfo
- FileProvider: https://developer.android.com/training/secure-file-sharing/share-file
- PackageInstaller: https://developer.android.com/reference/android/content/pm/PackageInstaller.Session#commit(android.content.IntentSender)
- FAQ de verificação (Brasil): https://developer.android.com/developer-verification/guides/faq?hl=pt-BR
- Visibilidade do GitHub: https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/managing-repository-settings/setting-repository-visibility
