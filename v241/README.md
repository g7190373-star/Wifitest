# WiFi Config Oficial 2.0.41 — assinatura permanente

A versão definitiva usa o identificador Android `br.com.wificonfig.stable` para poder coexistir com os aplicativos 2.0.39 e 2.0.40. Mantenha este identificador, a chave e o certificado fixados em `signing-cert.sha256` em todas as atualizações. Incremente versionCode e versionName ao publicar novas versões.

A chave privada não pertence a este repositório público.

## Configuração única no GitHub Actions
Cadastrar os segredos de repositório:
- WIFI_CONFIG_KEYSTORE_B64: Base64 do arquivo PKCS12 criptografado.
- WIFI_CONFIG_KEYSTORE_PASSWORD: senha do PKCS12.

Alias da chave: `wifi-config`. Guarde o arquivo PKCS12 e a senha separadamente em locais seguros. Não regenere a chave em builds futuros.

## Compilação
O workflow wifi-stable-release.yml exige os dois segredos. Antes de assinar, confere o SHA-256 do certificado exportado com o valor fixado no repositório; depois da assinatura, valida a assinatura Android e o certificado. Não existe fallback para assinatura debug.

O workflow wifi-v241-bootstrap.yml só produz um artefato técnico temporário **sem assinatura**, usado na primeira assinatura local. Ele nunca contém a chave privada ou a senha.

A base de configuração dos equipamentos e do histórico é a 2.0.40. As versões antigas permanecem em instalações separadas e seus históricos não são importados automaticamente.
