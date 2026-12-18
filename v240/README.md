# Wi-Fi Config 2.0.40 — revisão de teste

Base imutável: revisão 73b2c4ac933e7beadbd02125441b32abf3d2978e (2.0.39). O workflow sobrepõe exclusivamente os arquivos Java/HTML alterados em uma cópia de trabalho.

## Mudanças
- Resultado distingue parâmetros confirmados de envio sem confirmação, com instrução de conferência. Corrige abertura tardia do modal em caso de erro.
- Voltar durante configuração ativa do TP-Link XX530V ou XC220-G3 solicita confirmação e usa cancelamento existente. Alterações enviadas não são desfeitas.
- Melhoria de contraste, legibilidade, tamanhos dos alvos de toque e adaptação a telas estreitas; sem alteração dos parâmetros técnicos.
- Histórico com busca instantânea por login, SN e modelo, além de copiar resumo (Login/SN/Modelo/Data), mantendo persistência e deduplicação originais. Sem senhas no resumo.

## Testes
- 17 casos JavaScript usando DOM e ponte Android simulados.
- 8 casos de controle de fluxo do botão Voltar em Java com doubles.
- 18 casos Java dos métodos de busca/resumo e 11 verificações estáticas do histórico.
- Validação visual em telefone, gravação real em equipamentos e teste de instalação/assinatura ainda necessários.
