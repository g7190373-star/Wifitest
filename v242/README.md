# WiFi Config Oficial 2.0.42 – canal de atualizações

Pacote Android fixo br.com.wificonfig.stable; certificado permanente fixado na versão 2.0.41. O histórico instalado na versão Oficial permanece no mesmo pacote.

- Canal público HTTPS: branch wifi-updates, arquivo latest.json e APKs versionados em releases/.
- Publicar somente APKs assinados e verificados, com versionCode superior ao feed anterior.
- Atualizar o APK e latest.json atomicamente no mesmo commit. Nunca publicar a chave privada ou senha.
- O aplicativo verifica o SHA-256, pacote, versão superior e certificado antes do instalador Android; a confirmação cabe ao técnico.
- Manter a consulta separada da rede usada na configuração dos equipamentos; funcionamento offline permanece disponível.
- As instalações anteriores à 2.0.42 precisam receber esta versão uma vez manualmente. Somente versões com a mesma identidade e assinatura são atualizáveis por cima.

O workflow de release exige os segredos já definidos em v241 e publica depois que o APK é assinado e verificado. Para futura versão, incrementar versionCode/versionName, atualizar referências no workflow e manter pacote, certificado e feed.
