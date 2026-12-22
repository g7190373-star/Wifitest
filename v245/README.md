# Wi-Fi Config 2.0.45 — correção TP-Link

Base: 2.0.44 (sem diagnóstico inteligente). Mesmo pacote `br.com.wificonfig.stable`, versionCode 95, assinatura permanente.

- O detector só seleciona XX530V ou XC220-G3 quando o modelo está explícito em superfícies de identificação do painel e a leitura é estável. Não usa campos genéricos de PPPoE/login, IP, texto de SSID ou velocidade comercial para distinguir os dois. Se o firmware não informar o modelo antes do login, o técnico escolhe manualmente; não é feita autenticação automática durante a detecção.
- XC220: reaproveita painel já aberto na mesma rede, aguarda controles visíveis, faz até duas novas tentativas antes do limite de 28 s, invalida callbacks antigos, pausa em vez de travar. Se um retorno JavaScript durante uma etapa de gravação não chegar, pausa, sem repetir gravação automaticamente. Retome somente depois de conferir o painel.
- Mantém os perfis de configuração, VLAN, histórico, assinatura e atualização. A publicação no canal público fica pendente de teste físico.

Testes: `node v245/test_fingerprint.js`; `python3 v245/test_patch.py` (Java 17+). Inclui simulação do relógio/retornos do painel; não substitui teste em ONTs reais.
